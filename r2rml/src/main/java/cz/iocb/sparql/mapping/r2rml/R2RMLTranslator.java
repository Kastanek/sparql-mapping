package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.Conditions;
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
import cz.iocb.sparql.mapping.r2rml.model.JoinCondition;
import cz.iocb.sparql.mapping.r2rml.model.LogicalTable;
import cz.iocb.sparql.mapping.r2rml.model.ObjectMapSpec;
import cz.iocb.sparql.mapping.r2rml.model.PredicateObjectMap;
import cz.iocb.sparql.mapping.r2rml.model.SubjectMap;
import cz.iocb.sparql.mapping.r2rml.model.TermSource;
import cz.iocb.sparql.mapping.r2rml.model.TermType;
import cz.iocb.sparql.mapping.r2rml.model.TriplesMap;


/**
 * Walks parsed {@link TriplesMap}s and emits {@code addQuadMapping} /
 * {@code addIriClass} / {@code addVirtualTable} calls on a target
 * {@link SparqlDatabaseConfiguration}.
 *
 * <p>Runs in two passes so that an object map of shape
 * {@code rr:objectMap [ rr:parentTriplesMap <#TM> ]} can reuse the parent
 * TriplesMap's subject mapping.
 *
 * <p>Every quad mapping is registered as distinct: an RDF graph is a set, so
 * duplicate rows of a logical table must not expose duplicate triples (R2RML
 * section 11.1). The engine leaves the deduplication out where a key of the
 * table implies it.
 *
 * <p>Blank nodes are scoped to the graph they are generated into (R2RML
 * section 9.1): every constant target graph gets its own blank-node segment,
 * and a blank node generated into a row-dependent graph carries the graph IRI
 * in its value, so a blank-node term map yields one mapping per graph.
 */
final class R2RMLTranslator
{
    /**
     * A target graph of the generated triples: the default graph (no mapping), a constant named graph, or a graph
     * generated per row, whose IRI is the SQL expression {@code sql}. The triples go to the graph from the rows
     * satisfying {@code conditions}.
     */
    private record TargetGraph(TermMapping mapping, Iri constant, String sql, Conditions conditions)
    {
        static final TargetGraph DEFAULT = new TargetGraph(null, null, null, NO_CONDITIONS);
    }


    /** A subject term map, resolved per target graph. */
    private record Resolved(TriplesMap triplesMap, SourceTable table, Function<TargetGraph, TermMapping> subject)
    {
    }


    /** The blank-node segment of the blank nodes generated into row-dependent graphs. */
    private static final int ROW_GRAPH_SEGMENT = Integer.MAX_VALUE;

    private static final Conditions NO_CONDITIONS = new Conditions(true);

    private final IriClassPicker iriPicker;
    private final LiteralClassPicker literalPicker;
    private final ColumnTypeResolver columnTypes;
    private final Map<Iri, Integer> blankNodeSegments = new HashMap<>();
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
    }


    /** First pass: resolve every table and subject so references are independent of document order. */
    private Map<String, Resolved> resolveTriplesMaps(List<TriplesMap> triplesMaps,
            SparqlDatabaseConfiguration config) throws R2RMLParseException
    {
        Map<String, Resolved> resolvedById = new HashMap<>();

        // We need the full term mapping (not just its IriClass) because ref-object maps
        // reuse the parent's subject mapping as-is, and bnode / column / constant
        // subjects don't have a UserIriClass to share.
        for(TriplesMap tm : triplesMaps)
        {
            SourceTable table = resolveTable(config, tm.logicalTable());
            Function<TargetGraph, TermMapping> subject = buildSubject(config, table, tm.subject());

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

        emitSubjectClasses(config, resolved, targetGraphs(config, resolved.table(), subjectGraphs));

        for(PredicateObjectMap pom : tm.predicateObjectMaps())
        {
            List<TargetGraph> graphs = targetGraphs(config, resolved.table(), concat(subjectGraphs, pom.graphMaps()));
            emitPredicateObjectMap(config, resolved, pom, graphs, resolvedById);
        }
    }


    private static void emitSubjectClasses(SparqlDatabaseConfiguration config, Resolved resolved,
            List<TargetGraph> graphs)
    {
        ConstantIriMapping rdfType = constantIri(R2RMLVocab.RDF_TYPE);

        for(String classIri : resolved.triplesMap().subject().classes())
        {
            ConstantIriMapping classMapping = constantIri(classIri);
            for(TargetGraph graph : graphs)
                addTriples(config, resolved.table(), graph, resolved.subject().apply(graph), rdfType, classMapping);
        }
    }


    private void emitPredicateObjectMap(SparqlDatabaseConfiguration config, Resolved resolved,
            PredicateObjectMap pom, List<TargetGraph> graphs, Map<String, Resolved> resolvedById)
            throws R2RMLParseException
    {
        // Object mappings and reference-join columns are currently built inside this
        // predicate x object x graph expansion. If translation becomes a bottleneck,
        // prepare each object once (term mapping or resolved parent + JoinColumns) and
        // reuse it here; addQuadMapping must still run for every combination.
        for(TermSource predicateMap : pom.predicateMaps())
        {
            TermMapping predicate = buildIriTerm(config, resolved.table(), predicateMap);

            for(ObjectMapSpec object : pom.objects())
                for(TargetGraph graph : graphs)
                    emitObjectMap(config, resolved, predicate, object, graph, resolvedById);
        }
    }


    private void emitObjectMap(SparqlDatabaseConfiguration config, Resolved resolved, TermMapping predicate,
            ObjectMapSpec object, TargetGraph graph, Map<String, Resolved> resolvedById) throws R2RMLParseException
    {
        switch(object)
        {
            case ObjectMapSpec.TermObject term ->
                emitTermObject(config, resolved.table(), resolved.subject().apply(graph), predicate, term, graph);
            case ObjectMapSpec.RefObject ref ->
                emitRefObject(config, resolved, predicate, ref, graph, resolvedById);
        }
    }


    /**
     * Maps the graph maps of a position to distinct target graphs. Duplicates are collapsed, {@code rr:defaultGraph}
     * is the default graph, and an empty input yields the default graph alone.
     */
    private List<TargetGraph> targetGraphs(SparqlDatabaseConfiguration config, SourceTable table,
            List<TermSource> graphMaps) throws R2RMLParseException
    {
        LinkedHashSet<TermSource> distinct = new LinkedHashSet<>(graphMaps);
        if(distinct.isEmpty())
            return List.of(TargetGraph.DEFAULT);

        List<TargetGraph> graphs = new ArrayList<>(distinct.size());
        for(TermSource graphMap : distinct)
            graphs.addAll(targetGraph(config, table, graphMap));
        return graphs;
    }


    private List<TargetGraph> targetGraph(SparqlDatabaseConfiguration config, SourceTable table,
            TermSource graphMap) throws R2RMLParseException
    {
        return switch(graphMap)
        {
            case TermSource.ConstantIri constant when constant.iri().equals(R2RMLVocab.defaultGraph.getURI()) ->
                List.of(TargetGraph.DEFAULT);
            case TermSource.ConstantIri constant ->
                List.of(new TargetGraph(constantIri(constant.iri()), new Iri(constant.iri()), null, NO_CONDITIONS));
            case TermSource.Template template -> rowGraph(config, table, iriPicker.pick(config, table,
                    template.value()));
            case TermSource.Column column -> rowGraph(config, table, iriPicker.pickForColumn(table, column.name()));
            case TermSource.ConstantLiteral ignored ->
                throw new R2RMLSyntaxException("a graph map cannot use a literal constant");
        };
    }


    /**
     * A row-dependent graph map: a row goes to the graph its IRI names, except that the IRI {@code rr:defaultGraph}
     * names the default graph (R2RML section 9), where its blank nodes are those of the default graph.
     */
    private static List<TargetGraph> rowGraph(SparqlDatabaseConfiguration config, SourceTable table,
            IriClassPicker.IriMapping mapping)
    {
        String graph = "(" + mapping.sql() + ")::varchar";
        String defaultGraph = R2RMLSql.stringLiteral(R2RMLVocab.defaultGraph.getURI());

        return List.of(
                new TargetGraph(iriMapping(mapping), null, mapping.sql(),
                        config.createAreNotEqualCondition(table, graph, defaultGraph)),
                new TargetGraph(null, null, null, config.createAreEqualCondition(table, graph, defaultGraph)));
    }


    private static List<TermSource> concat(List<TermSource> a, List<TermSource> b)
    {
        List<TermSource> result = new ArrayList<>(a.size() + b.size());
        result.addAll(a);
        result.addAll(b);
        return result;
    }


    /** Registers the triples of one logical table as a distinct quad mapping. */
    private static void addTriples(SparqlDatabaseConfiguration config, SourceTable table, TargetGraph graph,
            TermMapping subject, TermMapping predicate, TermMapping object)
    {
        config.addQuadMapping(table, graph.mapping(), subject, predicate, object, graph.conditions(), true);
    }


    private Function<TargetGraph, TermMapping> buildSubject(SparqlDatabaseConfiguration config, SourceTable table,
            SubjectMap sm) throws R2RMLParseException
    {
        return switch(sm.termType())
        {
            case IRI ->
            {
                TermMapping subject = buildIriTerm(config, table, sm.source());
                yield graph -> subject;
            }
            case BLANK_NODE -> buildBlankNode(table, sm.source(),
                    "blank-node subject map must use rr:column or rr:template");
            case LITERAL -> throw new R2RMLSyntaxException("subject map cannot have rr:termType rr:Literal");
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


    /**
     * The blank-node mapping of the value in the graph: equal values yield one blank node within a graph and
     * distinct blank nodes across graphs (R2RML section 9.1). A constant graph has a segment of its own; in a
     * row-dependent graph, the value is prefixed by the graph IRI, which contains no space.
     */
    private Function<TargetGraph, TermMapping> blankNodeMapping(Column value)
    {
        return graph -> {
            if(graph.sql() == null)
                return new ParametrisedBlankNodeMapping(new StrBlankNodeInSegmentClass(blankNodeSegment(graph)),
                        List.of(value));

            Column scoped = R2RMLSql.varchar("(" + graph.sql() + ") || ' ' || (" + R2RMLSql.sql(value) + ")");
            return new ParametrisedBlankNodeMapping(new StrBlankNodeInSegmentClass(ROW_GRAPH_SEGMENT),
                    List.of(scoped));
        };
    }


    private int blankNodeSegment(TargetGraph graph)
    {
        return blankNodeSegments.computeIfAbsent(graph.constant(), key -> blankNodeSegments.size());
    }


    private void emitRefObject(SparqlDatabaseConfiguration config, Resolved child, TermMapping predicate,
            ObjectMapSpec.RefObject spec, TargetGraph graph, Map<String, Resolved> resolvedById)
            throws R2RMLParseException
    {
        String parentId = spec.parentTriplesMapId();
        Resolved parent = resolvedById.get(parentId);
        if(parent == null)
            throw new R2RMLSyntaxException("rr:parentTriplesMap references unknown TriplesMap " + parentId
                    + " (from " + child.triplesMap().id() + ")");

        SourceTable childTable = child.table();
        SourceTable parentTable = parent.table();
        TermMapping childSubject = child.subject().apply(graph);
        TermMapping parentSubject = parent.subject().apply(graph);
        List<JoinCondition> joins = spec.joins();

        if(joins.isEmpty())
        {
            if(!childTable.equals(parentTable))
                throw new R2RMLSyntaxException("rr:parentTriplesMap without rr:joinCondition requires the "
                        + "child and parent triples maps to share the same logical table (child table " + childTable
                        + ", parent table " + parentTable + ", from " + child.triplesMap().id() + ")");

            addTriples(config, childTable, graph, childSubject, predicate, parentSubject);
            return;
        }

        // A blank node of a row-dependent graph carries the graph IRI, which the child row
        // generates, but a join mapping takes the object from the parent table alone.
        if(graph.sql() != null && parent.triplesMap().subject().termType() == TermType.BLANK_NODE)
            throw new R2RMLUnsupportedException("a referencing object map to the blank-node subjects of "
                    + parentId + " cannot be generated into a row-dependent graph (from " + child.triplesMap().id()
                    + ")");

        List<Column> childCols = new ArrayList<>(joins.size());
        List<Column> parentCols = new ArrayList<>(joins.size());
        for(JoinCondition join : joins)
        {
            childCols.add(columnTypes.tableColumn(childTable, SqlIdentifiers.parseColumnName(join.childColumn())));
            parentCols.add(columnTypes.tableColumn(parentTable, SqlIdentifiers.parseColumnName(join.parentColumn())));
        }

        // The graph and the predicate are generated from the child row, like the subject (R2RML section 8).
        List<JoinColumns> joinColumns = List.of(new JoinColumns(childCols, parentCols));
        config.addQuadMapping(List.of(childTable, parentTable), joinColumns, 0, graph.mapping(), 0, childSubject, 0,
                predicate, 1, parentSubject, List.of(graph.conditions(), NO_CONDITIONS), List.of(true, true));
    }


    private void emitTermObject(SparqlDatabaseConfiguration config, SourceTable table, TermMapping subject,
            TermMapping predicate, ObjectMapSpec.TermObject spec, TargetGraph graph) throws R2RMLParseException
    {
        TermMapping object = switch(spec.termType())
        {
            case IRI -> buildIriTerm(config, table, spec.source());
            case LITERAL -> buildLiteralObject(config, table, spec);
            case BLANK_NODE -> buildBlankNode(table, spec.source(),
                    "blank-node object map must use rr:column or rr:template").apply(graph);
        };

        addTriples(config, table, graph, subject, predicate, object);
    }


    private TermMapping buildIriTerm(SparqlDatabaseConfiguration config, SourceTable table, TermSource source)
            throws R2RMLParseException
    {
        return switch(source)
        {
            case TermSource.ConstantIri constant -> constantIri(constant.iri());
            case TermSource.Template template -> iriMapping(iriPicker.pick(config, table, template.value()));
            case TermSource.Column column -> iriMapping(iriPicker.pickForColumn(table, column.name()));
            case TermSource.ConstantLiteral ignored ->
                throw new R2RMLSyntaxException("IRI term type cannot be combined with a literal constant");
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
                Column value = R2RMLTemplate.parse(template.value()).toLiteralSql(table, columnTypes);
                yield literalPicker.pickTemplate(value, spec.datatypeIri(), spec.language()).toTermMapping();
            }
            case TermSource.ConstantLiteral constant -> buildConstantLiteral(config, spec, constant.lexicalForm());
            case TermSource.ConstantIri ignored -> throw new R2RMLSyntaxException(
                    "LITERAL object map must specify rr:template, rr:column, or a literal rr:constant");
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

        Iri datatypeIri = new Iri(spec.datatypeIri() != null ? spec.datatypeIri() : LiteralClassPicker.XSD + "string");
        Literal literal = new TypedLiteral(lexicalForm, datatypeIri);
        Datatype datatype = config.getDatatype(datatypeIri);

        return new ConstantLiteralMapping(datatype == null ? BuiltinClasses.unsupportedType :
                datatype.getResourceClass(literal), literal);
    }


    private Function<TargetGraph, TermMapping> buildBlankNode(SourceTable table, TermSource source,
            String invalidSourceMessage) throws R2RMLParseException
    {
        return switch(source)
        {
            case TermSource.Column column -> blankNodeMapping(blankNodeForColumn(table, column.name()));
            case TermSource.Template template -> blankNodeMapping(blankNodeForTemplate(table, template.value()));
            case TermSource.ConstantIri ignored ->
                throw new R2RMLSyntaxException(invalidSourceMessage);
            case TermSource.ConstantLiteral ignored ->
                throw new R2RMLSyntaxException(invalidSourceMessage);
        };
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
            case LogicalTable.SqlQuery sq -> resolveView(config, sq.query());
        };
    }


    /**
     * Registers an R2RML view (R2RML section 5.2) as an engine virtual table computed by its query. Views of the same
     * query are one logical table, so a referencing object map between them needs no join condition. The result
     * columns and their types come from the metadata of the prepared query; nothing is known about their keys or
     * nullability, so the optimiser treats them conservatively. Character columns are read in the {@code "C"}
     * collation, as SPARQL compares and orders strings by code points.
     */
    private SourceTable resolveView(SparqlDatabaseConfiguration config, String sqlQuery) throws R2RMLParseException
    {
        String query = sqlQuery.strip().replaceFirst("(?:\\s*;)+$", "");

        VirtualTable existing = views.get(query);
        if(existing != null)
            return existing;

        VirtualTable table = new VirtualTable("r2rml_view_" + views.size());
        Map<String, String> columns = columnTypes.describeQuery(table, query);

        List<String> projection = new ArrayList<>(columns.size());
        List<TableColumn> tableColumns = new ArrayList<>(columns.size());

        for(Map.Entry<String, String> column : columns.entrySet())
        {
            TableColumn tableColumn = new TableColumn(column.getKey(), SqlType.of(column.getValue()));
            tableColumns.add(tableColumn);
            projection.add(R2RMLSql.isCharacterSqlType(column.getValue()) ?
                    "r2rml_query." + tableColumn + " COLLATE \"C\" AS " + tableColumn :
                    "r2rml_query." + tableColumn);
        }

        VirtualTableDefinition definition = new VirtualTableDefinition("SELECT " + String.join(", ", projection)
                + " FROM (" + query + ") AS r2rml_query");

        for(TableColumn column : tableColumns)
        {
            definition.addColumn(column);
            definition.addNullableColumn(column);
        }

        config.addVirtualTable(table, definition);
        views.put(query, table);
        return table;
    }


    private SourceTable parseTableRef(String tableName) throws R2RMLParseException
    {
        List<String> parts = tableNameParts(tableName);
        return parts.size() == 1 ? columnTypes.resolve(null, parts.get(0)) :
                columnTypes.resolve(parts.get(0), parts.get(1));
    }


    /** Splits an rr:tableName into its optional schema and its table name. */
    static List<String> tableNameParts(String tableName) throws R2RMLParseException
    {
        List<String> parts = SqlIdentifiers.parseQualifiedName(tableName);
        return switch(parts.size())
        {
            case 1, 2 -> parts;
            case 3 -> throw new R2RMLUnsupportedException(
                    "catalog-qualified rr:tableName is not supported by the engine table primitive: '" + tableName
                            + "'");
            default -> throw new R2RMLSyntaxException("malformed rr:tableName '" + tableName + "'");
        };
    }
}
