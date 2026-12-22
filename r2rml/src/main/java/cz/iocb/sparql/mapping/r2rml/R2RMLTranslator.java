package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.database.VirtualTable;
import cz.iocb.sparql.engine.database.VirtualTableDefinition;
import cz.iocb.sparql.engine.mapping.ConstantIriMapping;
import cz.iocb.sparql.engine.mapping.ConstantLiteralMapping;
import cz.iocb.sparql.engine.mapping.JoinTableQuadMapping.JoinColumns;
import cz.iocb.sparql.engine.mapping.ParametrisedBlankNodeMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedIriMapping;
import cz.iocb.sparql.engine.mapping.TermMapping;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.StrBlankNodeInSegmentClass;
import cz.iocb.sparql.engine.mapping.datatypes.Datatype;
import cz.iocb.sparql.engine.rdf.Iri;
import cz.iocb.sparql.engine.rdf.LangStringLiteral;
import cz.iocb.sparql.engine.rdf.Literal;
import cz.iocb.sparql.engine.rdf.TypedLiteral;
import cz.iocb.sparql.mapping.r2rml.QuadSource.Graph;
import cz.iocb.sparql.mapping.r2rml.model.JoinCondition;
import cz.iocb.sparql.mapping.r2rml.model.LogicalTable;
import cz.iocb.sparql.mapping.r2rml.model.ObjectMapSpec;
import cz.iocb.sparql.mapping.r2rml.model.PredicateObjectMap;
import cz.iocb.sparql.mapping.r2rml.model.SubjectMap;
import cz.iocb.sparql.mapping.r2rml.model.TermSource;
import cz.iocb.sparql.mapping.r2rml.model.TriplesMap;


/**
 * Adds the quad mappings, IRI classes and virtual tables of parsed {@link TriplesMap}s to a
 * {@link SparqlDatabaseConfiguration}. It runs in two passes, so that a referencing object map can use the subject
 * mapping of its parent triples map wherever the parent is in the document.
 *
 * <p>{@link QuadSource} combines overlapping sources and scopes blank nodes before registration.
 */
final class R2RMLTranslator
{
    private record Resolved(TriplesMap triplesMap, SourceTable table, TermMapping subject)
    {
    }


    private static final Pattern TRAILING_SEMICOLONS = Pattern.compile("(?:\\s*;)+$");

    private final IriClassPicker iriPicker;
    private final LiteralClassPicker literalPicker;
    private final ColumnTypeResolver columnTypes;
    private final Set<QuadSource> sources = new LinkedHashSet<>();
    private final Map<String, VirtualTable> views = new HashMap<>();


    R2RMLTranslator(IriClassPicker iriPicker, LiteralClassPicker literalPicker, ColumnTypeResolver columnTypes)
    {
        this.iriPicker = iriPicker;
        this.literalPicker = literalPicker;
        this.columnTypes = columnTypes;
    }


    void translate(List<TriplesMap> tms, SparqlDatabaseConfiguration config) throws R2RMLParseException
    {
        Map<String, Resolved> resolvedById = resolveTriplesMaps(tms, config);

        for(TriplesMap tm : tms)
            emitTriplesMap(config, resolvedById.get(tm.id()), resolvedById);

        QuadSource.register(config, sources);
    }


    /** Only translate rejections from the engine's registration calls. Translator invariants must still fail loudly. */
    static void registerWithEngine(String component, Runnable registration) throws R2RMLUnsupportedException
    {
        try
        {
            registration.run();
        }
        catch(IllegalArgumentException e)
        {
            throw new R2RMLUnsupportedException("the engine refused " + component + ": " + e.getMessage(), e);
        }
    }


    /** First pass: resolve every table and subject so references are independent of document order. */
    private Map<String, Resolved> resolveTriplesMaps(List<TriplesMap> triplesMaps,
            SparqlDatabaseConfiguration config) throws R2RMLParseException
    {
        Map<String, Resolved> resolvedById = new HashMap<>();

        // all tables first, ColumnTypeResolver.column needs the collations of all of them
        Map<String, SourceTable> tables = new HashMap<>();
        for(TriplesMap tm : triplesMaps)
            tables.put(tm.id(), resolveTable(config, tm.logicalTable()));

        for(TriplesMap tm : triplesMaps)
        {
            SourceTable table = tables.get(tm.id());
            TermMapping subject = buildSubject(config, table, tm.subject());

            resolvedById.put(tm.id(), new Resolved(tm, table, subject));
        }

        return resolvedById;
    }


    /** Second pass: emit all class and predicate-object quads for one triples map. */
    private void emitTriplesMap(SparqlDatabaseConfiguration config, Resolved resolved,
            Map<String, Resolved> resolvedById) throws R2RMLParseException
    {
        TriplesMap tm = resolved.triplesMap();
        List<TermSource> subjectGraphs = tm.subject().graphMaps();

        for(Graph graph : targetGraphs(config, resolved.table(), subjectGraphs))
            for(String classIri : tm.subject().classes())
                sources.add(new QuadSource(resolved.table(), graph, resolved.subject(),
                        constantIri(R2RMLVocab.RDF_TYPE), constantIri(classIri)));

        for(PredicateObjectMap pom : tm.predicateObjectMaps())
        {
            List<Graph> graphs = targetGraphs(config, resolved.table(), concat(subjectGraphs, pom.graphMaps()));
            for(TermSource source : new LinkedHashSet<>(pom.predicateMaps()))
            {
                TermMapping predicate = buildIriTerm(config, resolved.table(), source);
                for(ObjectMapSpec object : new LinkedHashSet<>(pom.objects()))
                    for(Graph graph : graphs)
                        switch(object)
                        {
                            case ObjectMapSpec.TermObject term ->
                                emitTermObject(config, resolved.table(), resolved.subject(), predicate, term, graph);
                            case ObjectMapSpec.RefObject ref ->
                                emitRefObject(config, resolved, predicate, ref, graph, resolvedById);
                        }
            }
        }
    }


    private List<Graph> targetGraphs(SparqlDatabaseConfiguration config, SourceTable table,
            List<TermSource> graphMaps) throws R2RMLParseException
    {
        if(graphMaps.isEmpty())
            return List.of(Graph.DEFAULT);

        List<Graph> graphs = new ArrayList<>();
        for(TermSource graphMap : new LinkedHashSet<>(graphMaps))
        {
            TermSource source = iriSource(graphMap);
            if(source instanceof TermSource.ConstantIri constant)
            {
                graphs.add(constant.iri().equals(R2RMLVocab.defaultGraph.getURI()) ? Graph.DEFAULT
                        : new Graph(constantIri(constant.iri()), null));
            }
            else
            {
                IriClassPicker.IriMapping iri = pickIri(config, table, source);
                String selector = R2RMLSql.text(iri.sql());
                graphs.add(new Graph(iriMapping(iri), selector));
                graphs.add(new Graph(null, selector));
            }
        }
        return graphs;
    }


    private static List<TermSource> concat(List<TermSource> a, List<TermSource> b)
    {
        List<TermSource> result = new ArrayList<>(a.size() + b.size());
        result.addAll(a);
        result.addAll(b);
        return result;
    }


    private TermMapping buildSubject(SparqlDatabaseConfiguration config, SourceTable table, SubjectMap sm)
            throws R2RMLParseException
    {
        return switch(sm.termType())
        {
            case IRI -> buildIriTerm(config, table, sm.source());
            case BLANK_NODE -> buildBlankNode(table, sm.source());
            case LITERAL -> throw new IllegalStateException("a subject map generates no literals");
        };
    }


    private static TermMapping iriMapping(IriClassPicker.IriMapping mapping)
    {
        return new ParametrisedIriMapping(mapping.iriClass(), mapping.columns());
    }


    /** Uses the natural lexical form to identify column-valued blank nodes. */
    private Column blankNodeForColumn(SourceTable table, String column) throws R2RMLParseException
    {
        String name = SqlIdentifiers.parseColumnName(column);
        String sqlType = columnTypes.typeOf(table, name);
        Column value = columnTypes.column(table, name);

        if(value.getType().equals(SqlType.VARCHAR))
            return value;

        return R2RMLSql.varchar(R2RMLSql.naturalLexical(R2RMLSql.sql(value), sqlType));
    }


    private Column blankNodeForTemplate(SourceTable table, String template) throws R2RMLParseException
    {
        return R2RMLTemplate.parse(template).toLiteralSql(table, columnTypes);
    }


    private static String effectiveQuery(LogicalTable table)
    {
        return switch(table)
        {
            case LogicalTable.BaseTableName base -> "SELECT * FROM " + base.tableName();
            case LogicalTable.SqlQuery view -> TRAILING_SEMICOLONS.matcher(view.query().strip()).replaceFirst("");
        };
    }


    private void emitRefObject(SparqlDatabaseConfiguration config, Resolved child, TermMapping predicate,
            ObjectMapSpec.RefObject spec, Graph graph, Map<String, Resolved> resolvedById)
            throws R2RMLParseException
    {
        String parentId = spec.parentTriplesMapId();
        Resolved parent = resolvedById.get(parentId);
        if(parent == null)
            throw new R2RMLSyntaxException("rr:parentTriplesMap references unknown TriplesMap " + parentId
                    + " (from " + child.triplesMap().id() + ")");

        SourceTable childTable = child.table();
        SourceTable parentTable = parent.table();
        TermMapping childSubject = child.subject();
        TermMapping parentSubject = parent.subject();
        List<JoinCondition> joins = spec.joins();

        if(joins.isEmpty())
        {
            if(!childTable.equals(parentTable) && !effectiveQuery(child.triplesMap().logicalTable())
                    .equals(effectiveQuery(parent.triplesMap().logicalTable())))
                throw new R2RMLSyntaxException("rr:parentTriplesMap without rr:joinCondition requires the "
                        + "child and parent triples maps to share the same logical table (child table " + childTable
                        + ", parent table " + parentTable + ", from " + child.triplesMap().id() + ")");

            if(!childTable.equals(parentTable))
                parentSubject = buildSubject(config, childTable, parent.triplesMap().subject());

            sources.add(new QuadSource(childTable, graph, childSubject, predicate, parentSubject));
            return;
        }

        List<Column> childCols = new ArrayList<>(joins.size());
        List<Column> parentCols = new ArrayList<>(joins.size());
        for(JoinCondition join : joins)
        {
            childCols.add(columnTypes.tableColumn(childTable, SqlIdentifiers.parseColumnName(join.childColumn())));
            parentCols.add(columnTypes.tableColumn(parentTable, SqlIdentifiers.parseColumnName(join.parentColumn())));
        }

        columnTypes.checkJoin(childTable, parentTable, childCols, parentCols);
        sources.add(new QuadSource(childTable, graph, childSubject, predicate, parentSubject, parentTable,
                new JoinColumns(childCols, parentCols)));
    }


    private void emitTermObject(SparqlDatabaseConfiguration config, SourceTable table, TermMapping subject,
            TermMapping predicate, ObjectMapSpec.TermObject spec, Graph graph) throws R2RMLParseException
    {
        TermMapping object = switch(spec.termType())
        {
            case IRI -> buildIriTerm(config, table, spec.source());
            case LITERAL -> buildLiteralObject(config, table, spec);
            case BLANK_NODE -> buildBlankNode(table, spec.source());
        };

        sources.add(new QuadSource(table, graph, subject, predicate, object));
    }


    private TermMapping buildIriTerm(SparqlDatabaseConfiguration config, SourceTable table, TermSource termMap)
            throws R2RMLParseException
    {
        TermSource source = iriSource(termMap);
        if(source instanceof TermSource.ConstantIri constant)
            return constantIri(constant.iri());

        return iriMapping(pickIri(config, table, source));
    }


    /**
     * A template without column references generates the same IRI for every row, so it is translated as that constant.
     * Its checked SQL would have no row value to keep the data error from being folded into an error of every query.
     */
    private TermSource iriSource(TermSource source) throws R2RMLParseException
    {
        if(source instanceof TermSource.Template template)
        {
            Optional<String> text = R2RMLTemplate.parse(template.value()).constantText();
            if(text.isPresent())
                return new TermSource.ConstantIri(iriPicker.constantIri(template.value(), text.get()));
        }

        return source;
    }


    /** The IRI class mapping of a row-dependent IRI term map. */
    private IriClassPicker.IriMapping pickIri(SparqlDatabaseConfiguration config, SourceTable table,
            TermSource source) throws R2RMLParseException
    {
        return switch(source)
        {
            case TermSource.Template template -> iriPicker.pick(config, table, template.value());
            case TermSource.Column column -> iriPicker.pickForColumn(table, column.name());
            default -> throw new IllegalStateException("not a row-dependent term map: " + source);
        };
    }


    private TermMapping buildLiteralObject(SparqlDatabaseConfiguration config, SourceTable table,
            ObjectMapSpec.TermObject spec) throws R2RMLParseException
    {
        return switch(spec.source())
        {
            case TermSource.Column column ->
                literalPicker.pickMapping(table, column.name(), spec.datatypeIri(), spec.language()).toTermMapping();
            case TermSource.Template template ->
            {
                R2RMLTemplate parsed = R2RMLTemplate.parse(template.value());
                Optional<String> text = parsed.constantText();

                // the same literal for every row, as a constant; see iriSource
                if(text.isPresent())
                {
                    String datatypeIri = spec.datatypeIri();
                    LiteralClassPicker.checkConstantTemplate(datatypeIri == null ? null
                            : config.getDatatype(new Iri(datatypeIri)), template.value(), text.get(), datatypeIri);
                    yield buildConstantLiteral(config, spec, text.get());
                }

                Column value = parsed.toLiteralSql(table, columnTypes);
                yield literalPicker.pickTemplate(value, spec.datatypeIri(), spec.language()).toTermMapping();
            }
            case TermSource.ConstantLiteral constant -> buildConstantLiteral(config, spec, constant.lexicalForm());
            case TermSource.ConstantIri constant -> throw new IllegalStateException("not a literal: " + constant);
        };
    }


    /**
     * A constant literal keeps exactly the lexical form the mapping gives: the datatype classifies it into the
     * engine class of that form, canonical or not, and a datatype the engine does not know keeps it as a term.
     */
    private static TermMapping buildConstantLiteral(SparqlDatabaseConfiguration config,
            ObjectMapSpec.TermObject spec, String lexicalForm)
    {
        if(spec.language() != null)
            return new ConstantLiteralMapping(BuiltinClasses.rdfLangString,
                    new LangStringLiteral(lexicalForm, spec.language().toLowerCase(Locale.ROOT)));

        Iri datatypeIri = new Iri(spec.datatypeIri() != null ? spec.datatypeIri() : R2RMLVocab.XSD_STRING);
        Literal literal = new TypedLiteral(lexicalForm, datatypeIri);
        Datatype datatype = config.getDatatype(datatypeIri);

        return new ConstantLiteralMapping(datatype == null ? BuiltinClasses.unsupportedType :
                datatype.getResourceClass(literal), literal);
    }


    private TermMapping buildBlankNode(SourceTable table, TermSource source) throws R2RMLParseException
    {
        Column value = switch(source)
        {
            case TermSource.Column column -> blankNodeForColumn(table, column.name());
            case TermSource.Template template -> blankNodeForTemplate(table, template.value());
            default -> throw new IllegalStateException("a blank-node term map is row-dependent: " + source);
        };
        return new ParametrisedBlankNodeMapping(new StrBlankNodeInSegmentClass(0), List.of(value));
    }


    private static ConstantIriMapping constantIri(String iri)
    {
        return new ConstantIriMapping(new Iri(iri));
    }


    /** Resolves a parsed {@link LogicalTable} to an engine source table. */
    private SourceTable resolveTable(SparqlDatabaseConfiguration config, LogicalTable logicalTable)
            throws R2RMLParseException
    {
        return switch(logicalTable)
        {
            case LogicalTable.BaseTableName(String tableName) -> parseTableRef(tableName);
            case LogicalTable.SqlQuery sq -> resolveView(config, effectiveQuery(sq));
        };
    }


    /**
     * Registers an R2RML view (R2RML section 5.2) as an engine virtual table computed by its query. Views of the same
     * query are one logical table, so a referencing object map between them needs no join condition. The result
     * columns and their types come from the metadata of the query read with no rows; nothing is known about their keys
     * or nullability, so the optimiser treats them conservatively. The columns keep the collations of the query, which
     * joins compare by; {@link ColumnTypeResolver#column} collates the terms.
     */
    private SourceTable resolveView(SparqlDatabaseConfiguration config, String query) throws R2RMLParseException
    {
        VirtualTable existing = views.get(query);
        if(existing != null)
            return existing;

        VirtualTable table = new VirtualTable("r2rml_view_" + views.size());
        Map<String, String> columns = columnTypes.describeQuery(table, query);

        VirtualTableDefinition definition = new VirtualTableDefinition(R2RMLSql.viewQuery(query));
        for(Map.Entry<String, String> entry : columns.entrySet())
        {
            TableColumn column = new TableColumn(entry.getKey(), SqlType.of(entry.getValue()));
            definition.addColumn(column);
            definition.addNullableColumn(column);
        }

        registerWithEngine("R2RML view " + table, () -> config.addVirtualTable(table, definition));
        views.put(query, table);
        return table;
    }


    /** Resolves an {@code rr:tableName}, which may be qualified by a schema, and that by a catalog. */
    private SourceTable parseTableRef(String tableName) throws R2RMLParseException
    {
        List<String> parts = SqlIdentifiers.parseQualifiedName(tableName);
        return switch(parts.size())
        {
            case 1 -> columnTypes.resolve(null, null, parts.get(0));
            case 2 -> columnTypes.resolve(null, parts.get(0), parts.get(1));
            case 3 -> columnTypes.resolve(parts.get(0), parts.get(1), parts.get(2));
            default -> throw new R2RMLSyntaxException("malformed rr:tableName '" + tableName + "'");
        };
    }
}
