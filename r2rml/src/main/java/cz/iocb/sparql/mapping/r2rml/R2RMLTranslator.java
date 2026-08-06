package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.ConstantIriMapping;
import cz.iocb.sparql.engine.mapping.ConstantLiteralMapping;
import cz.iocb.sparql.engine.mapping.JoinTableQuadMapping.JoinColumns;
import cz.iocb.sparql.engine.mapping.NodeMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedBlankNodeMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedIriMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedLiteralMapping;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.BuiltinDataTypes;
import cz.iocb.sparql.engine.mapping.classes.DataType;
import cz.iocb.sparql.engine.mapping.classes.LangStringConstantTagClass;
import cz.iocb.sparql.engine.mapping.classes.LiteralClass;
import cz.iocb.sparql.engine.parser.model.IRI;
import cz.iocb.sparql.engine.parser.model.expression.Literal;
import cz.iocb.sparql.mapping.r2rml.model.JoinCondition;
import cz.iocb.sparql.mapping.r2rml.model.LogicalTable;
import cz.iocb.sparql.mapping.r2rml.model.ObjectMapSpec;
import cz.iocb.sparql.mapping.r2rml.model.PredicateObjectMap;
import cz.iocb.sparql.mapping.r2rml.model.SubjectMap;
import cz.iocb.sparql.mapping.r2rml.model.TermSource;
import cz.iocb.sparql.mapping.r2rml.model.TriplesMap;


/**
 * Walks parsed {@link TriplesMap}s and emits {@code addQuadMapping} /
 * {@code addIriClass} calls on a target {@link SparqlDatabaseConfiguration}.
 *
 * <p>Runs in two passes so that an object map of shape
 * {@code rr:objectMap [ rr:parentTriplesMap <#TM> ]} can reuse the parent
 * TriplesMap's subject {@link NodeMapping} instance.
 */
final class R2RMLTranslator
{
    private record Resolved(TriplesMap triplesMap, Table table, NodeMapping subject)
    {
    }


    private final IriClassPicker iriPicker;
    private final LiteralClassPicker literalPicker;
    private final ColumnTypeResolver columnTypes;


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

        for(DataType dataType : literalPicker.userDataTypes())
            config.addDataType(dataType);
    }


    /** First pass: resolve every table and subject so references are independent of document order. */
    private Map<String, Resolved> resolveTriplesMaps(List<TriplesMap> triplesMaps,
            SparqlDatabaseConfiguration config) throws R2RMLParseException
    {
        Map<String, Resolved> resolvedById = new HashMap<>();

        // We need the full NodeMapping (not just its IriClass) because ref-object maps
        // reuse the parent's subject mapping as-is, and bnode / column / constant
        // subjects don't have a UserIriClass to share.
        for(TriplesMap tm : triplesMaps)
        {
            Table table = columnTypes.resolve(resolveTable(tm.logicalTable()));
            NodeMapping subject = buildSubject(config, table, tm.subject());

            resolvedById.put(tm.id(), new Resolved(tm, table, subject));
        }

        return resolvedById;
    }


    /** Second pass: emit all class and predicate-object quads for one triples map. */
    private void emitTriplesMap(SparqlDatabaseConfiguration config, Resolved resolved,
            Map<String, Resolved> resolvedById) throws R2RMLParseException
    {
        TriplesMap tm = resolved.triplesMap();
        List<String> subjectGraphs = tm.subject().graphIris();

        emitSubjectClasses(config, resolved, targetGraphs(subjectGraphs));

        for(PredicateObjectMap pom : tm.predicateObjectMaps())
        {
            List<ConstantIriMapping> graphs = targetGraphs(concat(subjectGraphs, pom.graphIris()));
            emitPredicateObjectMap(config, resolved, pom, graphs, resolvedById);
        }
    }


    private static void emitSubjectClasses(SparqlDatabaseConfiguration config, Resolved resolved,
            List<ConstantIriMapping> graphs)
    {
        ConstantIriMapping rdfType = constantIri(R2RMLVocab.RDF_TYPE);

        for(String classIri : resolved.triplesMap().subject().classes())
        {
            ConstantIriMapping classMapping = constantIri(classIri);
            for(ConstantIriMapping graph : graphs)
                config.addQuadMapping(resolved.table(), graph, resolved.subject(), rdfType, classMapping);
        }
    }


    private void emitPredicateObjectMap(SparqlDatabaseConfiguration config, Resolved resolved,
            PredicateObjectMap pom, List<ConstantIriMapping> graphs, Map<String, Resolved> resolvedById)
            throws R2RMLParseException
    {
        // Object mappings and reference-join columns are currently built inside this
        // predicate x object x graph expansion. If translation becomes a bottleneck,
        // prepare each object once (NodeMapping or resolved parent + JoinColumns) and
        // reuse it here; addQuadMapping must still run for every combination.
        for(String predicateIri : pom.predicates())
        {
            ConstantIriMapping predicate = constantIri(predicateIri);

            for(ObjectMapSpec object : pom.objects())
                for(ConstantIriMapping graph : graphs)
                    emitObjectMap(config, resolved, predicate, object, graph, resolvedById);
        }
    }


    private void emitObjectMap(SparqlDatabaseConfiguration config, Resolved resolved,
            ConstantIriMapping predicate, ObjectMapSpec object, ConstantIriMapping graph,
            Map<String, Resolved> resolvedById) throws R2RMLParseException
    {
        switch(object)
        {
            case ObjectMapSpec.TermObject term ->
                emitTermObject(config, resolved.table(), resolved.subject(), predicate, term, graph);
            case ObjectMapSpec.RefObject ref ->
                emitRefObject(config, resolved, predicate, ref, graph, resolvedById);
        }
    }


    /**
     * Maps a list of parsed graph IRIs (with {@code null} denoting
     * {@code rr:defaultGraph}) to distinct engine graph mappings. Duplicates are
     * collapsed, and an empty input yields a single default-graph mapping.
     */
    private static List<ConstantIriMapping> targetGraphs(List<String> graphIris)
    {
        LinkedHashSet<String> distinct = new LinkedHashSet<>(graphIris);
        if(distinct.isEmpty())
            distinct.add(null);

        List<ConstantIriMapping> mappings = new ArrayList<>(distinct.size());
        for(String iri : distinct)
            mappings.add(graphMapping(iri));
        return mappings;
    }


    private static List<String> concat(List<String> a, List<String> b)
    {
        List<String> result = new ArrayList<>(a.size() + b.size());
        result.addAll(a);
        result.addAll(b);
        return result;
    }


    private NodeMapping buildSubject(SparqlDatabaseConfiguration config, Table table, SubjectMap sm)
            throws R2RMLParseException
    {
        return switch(sm.termType())
        {
            case IRI -> buildIriTerm(config, table, sm.source());
            case BLANK_NODE -> buildBlankNode(table, sm.source(),
                    "blank-node subject map must use rr:column or rr:template");
            case LITERAL -> throw new R2RMLSyntaxException("subject map cannot have rr:termType rr:Literal");
        };
    }


    private NodeMapping buildTemplateIri(SparqlDatabaseConfiguration config, Table table, String template)
            throws R2RMLParseException
    {
        return registerIri(config, iriPicker.pick(table, template));
    }


    private NodeMapping buildColumnIri(SparqlDatabaseConfiguration config, Table table, String column)
            throws R2RMLParseException
    {
        return registerIri(config, iriPicker.pickForColumn(table, column));
    }


    private static NodeMapping registerIri(SparqlDatabaseConfiguration config, IriClassPicker.IriMapping mapping)
    {
        config.addIriClass(mapping.iriClass());
        return new ParametrisedIriMapping(mapping.iriClass(), mapping.columns());
    }


    /** Uses the natural lexical form to identify column-valued blank nodes. */
    private NodeMapping blankNodeForColumn(Table table, String column) throws R2RMLParseException
    {
        String name = SqlIdentifiers.parseColumnName(column);
        String sqlType = columnTypes.typeOf(table, name);
        String lexical = R2RMLSql.naturalLexical(SqlIdentifiers.column(name).toString(), sqlType);

        return new ParametrisedBlankNodeMapping(BuiltinClasses.bnodeStrBlankNode,
                List.of(new ExpressionColumn("(" + lexical + ")::varchar")));
    }


    private NodeMapping blankNodeForTemplate(Table table, String template) throws R2RMLParseException
    {
        Column value = R2RMLTemplate.parse(template).toLiteralSql(table, columnTypes);
        return new ParametrisedBlankNodeMapping(BuiltinClasses.bnodeStrBlankNode, List.of(value));
    }


    private void emitRefObject(SparqlDatabaseConfiguration config, Resolved child, ConstantIriMapping predicate,
            ObjectMapSpec.RefObject spec, ConstantIriMapping graph, Map<String, Resolved> resolvedById)
            throws R2RMLParseException
    {
        String parentId = spec.parentTriplesMapId();
        Resolved parent = resolvedById.get(parentId);
        if(parent == null)
            throw new R2RMLSyntaxException("rr:parentTriplesMap references unknown TriplesMap " + parentId
                    + " (from " + child.triplesMap().id() + ")");

        Table childTable = child.table();
        Table parentTable = parent.table();
        List<JoinCondition> joins = spec.joins();

        if(joins.isEmpty())
        {
            if(!childTable.equals(parentTable))
                throw new R2RMLSyntaxException("rr:parentTriplesMap without rr:joinCondition requires the "
                        + "child and parent triples maps to share the same logical table (child table " + childTable
                        + ", parent table " + parentTable + ", from " + child.triplesMap().id() + ")");

            config.addQuadMapping(childTable, graph, child.subject(), predicate, parent.subject());
            return;
        }

        List<Column> childCols = new ArrayList<>(joins.size());
        List<Column> parentCols = new ArrayList<>(joins.size());
        for(JoinCondition join : joins)
        {
            String childColumn = SqlIdentifiers.parseColumnName(join.childColumn());
            String parentColumn = SqlIdentifiers.parseColumnName(join.parentColumn());
            columnTypes.typeOf(childTable, childColumn);
            columnTypes.typeOf(parentTable, parentColumn);
            childCols.add(SqlIdentifiers.column(childColumn));
            parentCols.add(SqlIdentifiers.column(parentColumn));
        }

        List<JoinColumns> joinColumns = List.of(new JoinColumns(childCols, parentCols));
        config.addQuadMapping(List.of(childTable, parentTable), joinColumns, graph, child.subject(), predicate,
                parent.subject());
    }


    private void emitTermObject(SparqlDatabaseConfiguration config, Table table, NodeMapping subject,
            ConstantIriMapping predicate, ObjectMapSpec.TermObject spec, ConstantIriMapping graph)
            throws R2RMLParseException
    {
        NodeMapping object = switch(spec.termType())
        {
            case IRI -> buildIriTerm(config, table, spec.source());
            case LITERAL -> buildLiteralObject(table, spec);
            case BLANK_NODE -> buildBlankNode(table, spec.source(),
                    "blank-node object map must use rr:column or rr:template");
        };

        config.addQuadMapping(table, graph, subject, predicate, object);
    }


    private NodeMapping buildIriTerm(SparqlDatabaseConfiguration config, Table table, TermSource source)
            throws R2RMLParseException
    {
        return switch(source)
        {
            case TermSource.ConstantIri constant -> constantIri(constant.iri());
            case TermSource.Template template -> buildTemplateIri(config, table, template.value());
            case TermSource.Column column -> buildColumnIri(config, table, column.name());
            case TermSource.ConstantLiteral ignored ->
                throw new R2RMLSyntaxException("IRI term type cannot be combined with a literal constant");
        };
    }


    private NodeMapping buildLiteralObject(Table table, ObjectMapSpec.TermObject spec) throws R2RMLParseException
    {
        return switch(spec.source())
        {
            case TermSource.Column column ->
            {
                LiteralClassPicker.LiteralMapping mapping = literalPicker.pickMapping(table, column.name(),
                        spec.datatypeIri(), spec.language());
                yield new ParametrisedLiteralMapping(mapping.literalClass(), mapping.columns());
            }
            case TermSource.Template template ->
            {
                Column value = R2RMLTemplate.parse(template.value()).toLiteralSql(table, columnTypes);
                LiteralClassPicker.LiteralMapping mapping = literalPicker.pickTemplate(value, spec.datatypeIri(),
                        spec.language());
                yield new ParametrisedLiteralMapping(mapping.literalClass(), mapping.columns());
            }
            case TermSource.ConstantLiteral constant -> buildConstantLiteral(spec, constant.lexicalForm());
            case TermSource.ConstantIri ignored -> throw new R2RMLSyntaxException(
                    "LITERAL object map must specify rr:template, rr:column, or a literal rr:constant");
        };
    }


    private NodeMapping buildConstantLiteral(ObjectMapSpec.TermObject spec, String lexicalForm)
    {
        if(spec.language() != null)
            return new ConstantLiteralMapping(LangStringConstantTagClass.get(spec.language()),
                    new Literal(lexicalForm, spec.language()));

        if(spec.datatypeIri() != null)
        {
            DataType dataType = literalPicker.dataTypeFor(spec.datatypeIri());
            LiteralClass literalClass = (LiteralClass) dataType.getResourceClass(new Literal(lexicalForm, dataType));
            return new ConstantLiteralMapping(literalClass, new Literal(lexicalForm, dataType));
        }

        return new ConstantLiteralMapping(BuiltinClasses.xsdString,
                new Literal(lexicalForm, BuiltinDataTypes.xsdStringType));
    }


    private NodeMapping buildBlankNode(Table table, TermSource source, String invalidSourceMessage)
            throws R2RMLParseException
    {
        return switch(source)
        {
            case TermSource.Column column -> blankNodeForColumn(table, column.name());
            case TermSource.Template template -> blankNodeForTemplate(table, template.value());
            case TermSource.ConstantIri ignored ->
                throw new R2RMLSyntaxException(invalidSourceMessage);
            case TermSource.ConstantLiteral ignored ->
                throw new R2RMLSyntaxException(invalidSourceMessage);
        };
    }


    private static ConstantIriMapping graphMapping(String iri)
    {
        return iri == null ? null : constantIri(iri);
    }


    private static ConstantIriMapping constantIri(String iri)
    {
        return new ConstantIriMapping(new IRI(iri));
    }


    /** Resolves a parsed {@link LogicalTable} to an engine {@link Table}. */
    static Table resolveTable(LogicalTable logicalTable) throws R2RMLParseException
    {
        return switch(logicalTable)
        {
            case LogicalTable.BaseTableName(String tableName) -> parseTableRef(tableName);
            case LogicalTable.SqlQuery sq -> throw new R2RMLUnsupportedException(
                    "rr:sqlQuery-backed logical tables are not yet supported: the engine has no "
                            + "query-backed table primitive to translate the SQL view into");
        };
    }


    static Table parseTableRef(String tableName) throws R2RMLParseException
    {
        List<String> parts = SqlIdentifiers.parseQualifiedName(tableName);
        return switch(parts.size())
        {
            case 1 -> new Table(parts.get(0));
            case 2 -> new Table(parts.get(0), parts.get(1));
            case 3 -> throw new R2RMLUnsupportedException(
                    "catalog-qualified rr:tableName is not supported by the engine Table primitive: '" + tableName
                            + "'");
            default -> throw new R2RMLSyntaxException("malformed rr:tableName '" + tableName + "'");
        };
    }
}
