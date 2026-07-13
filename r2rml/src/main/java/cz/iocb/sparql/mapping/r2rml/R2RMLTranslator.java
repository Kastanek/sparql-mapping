package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.mapping.BlankNodeLiteral;
import cz.iocb.sparql.engine.mapping.ConstantBlankNodeMapping;
import cz.iocb.sparql.engine.mapping.ConstantIriMapping;
import cz.iocb.sparql.engine.mapping.ConstantLiteralMapping;
import cz.iocb.sparql.engine.mapping.JoinTableQuadMapping.JoinColumns;
import cz.iocb.sparql.engine.mapping.NodeMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedBlankNodeMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedIriMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedLiteralMapping;
import cz.iocb.sparql.engine.mapping.classes.BlankNodeClass;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.BuiltinDataTypes;
import cz.iocb.sparql.engine.mapping.classes.DataType;
import cz.iocb.sparql.engine.mapping.classes.LangStringConstantTagClass;
import cz.iocb.sparql.engine.mapping.classes.LiteralClass;
import cz.iocb.sparql.engine.mapping.classes.UserIriClass;
import cz.iocb.sparql.engine.parser.model.IRI;
import cz.iocb.sparql.engine.parser.model.expression.Literal;
import cz.iocb.sparql.mapping.r2rml.model.JoinCondition;
import cz.iocb.sparql.mapping.r2rml.model.LogicalTable;
import cz.iocb.sparql.mapping.r2rml.model.ObjectMapSpec;
import cz.iocb.sparql.mapping.r2rml.model.PredicateObjectMap;
import cz.iocb.sparql.mapping.r2rml.model.SubjectMap;
import cz.iocb.sparql.mapping.r2rml.model.TermType;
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
        Map<String, NodeMapping> subjectByTm = new HashMap<>();
        Map<String, Table> tableByTm = new HashMap<>();
        Map<String, TriplesMap> tmsById = new HashMap<>();

        for(TriplesMap tm : tms)
            tmsById.put(tm.id(), tm);

        // Pass 1: resolve the subject NodeMapping + table for every TM. We need
        // the full NodeMapping (not just its IriClass) because ref-object maps
        // reuse the parent's subject mapping as-is, and bnode / column / constant
        // subjects don't have a UserIriClass to share.
        for(TriplesMap tm : tms)
        {
            Table table = resolveTable(tm.logicalTable());
            columnTypes.requireTable(table);
            NodeMapping subject = buildSubject(config, table, tm.subject());

            tableByTm.put(tm.id(), table);
            subjectByTm.put(tm.id(), subject);
        }

        // Pass 2: emit quads.
        for(TriplesMap tm : tms)
        {
            Table table = tableByTm.get(tm.id());
            NodeMapping subject = subjectByTm.get(tm.id());
            List<String> subjectGraphs = tm.subject().graphIris();

            List<ConstantIriMapping> classGraphs = targetGraphs(subjectGraphs);
            for(String cls : tm.subject().classes())
            {
                ConstantIriMapping rdfType = new ConstantIriMapping(new IRI(R2RMLVocab.RDF_TYPE));
                ConstantIriMapping classIri = new ConstantIriMapping(new IRI(cls));
                for(ConstantIriMapping graph : classGraphs)
                    config.addQuadMapping(table, graph, subject, rdfType, classIri);
            }

            for(PredicateObjectMap pom : tm.predicateObjectMaps())
            {
                List<ConstantIriMapping> graphs = targetGraphs(concat(subjectGraphs, pom.graphIris()));

                for(String predicateIri : pom.predicates())
                {
                    ConstantIriMapping predicate = new ConstantIriMapping(new IRI(predicateIri));
                    for(ObjectMapSpec object : pom.objects())
                        for(ConstantIriMapping graph : graphs)
                            emitObject(config, tm, table, subject, predicate, object, graph, subjectByTm, tableByTm,
                                    tmsById);
                }
            }
        }
    }


    /**
     * Maps a list of parsed graph IRIs (with {@code null} denoting
     * {@code rr:defaultGraph}) to distinct engine graph mappings. Duplicates are
     * collapsed, and an empty input yields a single default-graph mapping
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
        if(sm.termType() == TermType.IRI)
        {
            if(sm.template() != null)
            {
                UserIriClass iri = iriPicker.pick(table, sm.template());
                config.addIriClass(iri);
                return new ParametrisedIriMapping(iri, templateColumns(sm.template()));
            }
            if(sm.column() != null)
            {
                UserIriClass iri = iriPicker.pickForColumn(table, sm.column());
                config.addIriClass(iri);
                return new ParametrisedIriMapping(iri, List.of(new TableColumn(sm.column())));
            }
            // constantIri
            return new ConstantIriMapping(new IRI(sm.constantIri()));
        }

        // BLANK_NODE
        if(sm.column() != null)
        {
            BlankNodeClass cls = bnodeClassFor(table, sm.column());
            return new ParametrisedBlankNodeMapping(cls, List.of(new TableColumn(sm.column())));
        }
        if(sm.template() != null)
            throw new R2RMLUnsupportedException(
                    "rr:termType rr:BlankNode with rr:template is not supported (table " + table + ")");
        // constantIri with BLANK_NODE — interpret as a labelled constant blank node.
        return new ConstantBlankNodeMapping(new BlankNodeLiteral(sm.constantIri(), BuiltinClasses.bnodeStrBlankNode));
    }


    private BlankNodeClass bnodeClassFor(Table table, String column) throws R2RMLParseException
    {
        String typeName = columnTypes.typeOf(table, column);
        return switch(typeName)
        {
            case "int2", "int4", "int8" -> BuiltinClasses.bnodeIntBlankNode;
            default -> BuiltinClasses.bnodeStrBlankNode;
        };
    }


    private void emitObject(SparqlDatabaseConfiguration config, TriplesMap tm, Table table, NodeMapping subject,
            ConstantIriMapping predicate, ObjectMapSpec spec, ConstantIriMapping graph,
            Map<String, NodeMapping> subjectByTm, Map<String, Table> tableByTm,
            Map<String, TriplesMap> tmsById) throws R2RMLParseException
    {
        switch(spec)
        {
            case ObjectMapSpec.TermObject t -> emitTermObject(config, table, subject, predicate, t, graph);
            case ObjectMapSpec.RefObject(String parentId, List<JoinCondition> joins) ->
            {
                TriplesMap parentTm = tmsById.get(parentId);
                if(parentTm == null)
                    throw new R2RMLSyntaxException("rr:parentTriplesMap references unknown TriplesMap " + parentId
                            + " (from " + tm.id() + ")");

                Table parentTable = tableByTm.get(parentId);
                NodeMapping object = subjectByTm.get(parentId);

                if(joins.isEmpty())
                {
                    if(!table.equals(parentTable))
                        throw new R2RMLSyntaxException("rr:parentTriplesMap without rr:joinCondition requires the "
                                + "child and parent triples maps to share the same logical table (child table " + table
                                + ", parent table " + parentTable + ", from " + tm.id() + ")");

                    config.addQuadMapping(table, graph, subject, predicate, object);
                }
                else
                {
                    List<Column> childCols = new ArrayList<>(joins.size());
                    List<Column> parentCols = new ArrayList<>(joins.size());
                    for(JoinCondition j : joins)
                    {
                        columnTypes.typeOf(table, j.childColumn());
                        columnTypes.typeOf(parentTable, j.parentColumn());
                        childCols.add(new TableColumn(j.childColumn()));
                        parentCols.add(new TableColumn(j.parentColumn()));
                    }
                    List<JoinColumns> joinCols = List.of(new JoinColumns(childCols, parentCols));

                    config.addQuadMapping(List.of(table, parentTable), joinCols, graph, subject, predicate, object);
                }
            }
        }
    }


    private void emitTermObject(SparqlDatabaseConfiguration config, Table table, NodeMapping subject,
            ConstantIriMapping predicate, ObjectMapSpec.TermObject spec, ConstantIriMapping graph)
            throws R2RMLParseException
    {
        NodeMapping object = switch(spec.termType())
        {
            case IRI -> buildIriObject(config, table, spec);
            case LITERAL -> buildLiteralObject(table, spec);
            case BLANK_NODE -> buildBlankNodeObject(table, spec);
        };

        config.addQuadMapping(table, graph, subject, predicate, object);
    }


    private NodeMapping buildIriObject(SparqlDatabaseConfiguration config, Table table, ObjectMapSpec.TermObject spec)
            throws R2RMLParseException
    {
        if(spec.constantIri() != null)
            return new ConstantIriMapping(new IRI(spec.constantIri()));

        if(spec.template() != null)
        {
            UserIriClass iri = iriPicker.pick(table, spec.template());
            config.addIriClass(iri);
            return new ParametrisedIriMapping(iri, templateColumns(spec.template()));
        }

        if(spec.column() != null)
        {
            UserIriClass iri = iriPicker.pickForColumn(table, spec.column());
            config.addIriClass(iri);
            return new ParametrisedIriMapping(iri, List.of(new TableColumn(spec.column())));
        }

        // constantLiteralLex with IRI term type — invalid combination, parser
        // should already have rejected this.
        throw new R2RMLSyntaxException("IRI term type cannot be combined with a literal constant");
    }


    private NodeMapping buildLiteralObject(Table table, ObjectMapSpec.TermObject spec) throws R2RMLParseException
    {
        if(spec.column() != null)
        {
            LiteralClass cls = literalPicker.pick(table, spec.column(), spec.datatypeIri(), spec.language());
            return new ParametrisedLiteralMapping(cls, List.of(new TableColumn(spec.column())));
        }

        if(spec.constantLiteralLex() != null)
        {
            if(spec.language() != null)
                return new ConstantLiteralMapping(LangStringConstantTagClass.get(spec.language()),
                        new Literal(spec.constantLiteralLex(), spec.language()));

            if(spec.datatypeIri() != null)
            {
                DataType dataType = dataTypeFor(spec.datatypeIri());
                if(dataType == null)
                    throw new R2RMLUnsupportedException(
                            "rr:datatype <" + spec.datatypeIri() + "> is not supported on a literal constant");
                LiteralClass cls = (LiteralClass) dataType.getResourceClass(
                        new Literal(spec.constantLiteralLex(), dataType));
                return new ConstantLiteralMapping(cls, new Literal(spec.constantLiteralLex(), dataType));
            }

            return new ConstantLiteralMapping(BuiltinClasses.xsdString,
                    new Literal(spec.constantLiteralLex(), BuiltinDataTypes.xsdStringType));
        }

        throw new R2RMLSyntaxException("LITERAL object map must specify rr:column or a literal rr:constant");
    }


    private NodeMapping buildBlankNodeObject(Table table, ObjectMapSpec.TermObject spec) throws R2RMLParseException
    {
        if(spec.column() != null)
        {
            BlankNodeClass cls = bnodeClassFor(table, spec.column());
            return new ParametrisedBlankNodeMapping(cls, List.of(new TableColumn(spec.column())));
        }

        if(spec.constantIri() != null)
            return new ConstantBlankNodeMapping(
                    new BlankNodeLiteral(spec.constantIri(), BuiltinClasses.bnodeStrBlankNode));

        throw new R2RMLUnsupportedException(
                "rr:termType rr:BlankNode with rr:template is not supported on object maps");
    }


    /**
     * Maps an xsd datatype IRI to the engine's parallel {@link DataType}
     * constant, or {@code null} for IRIs the engine doesn't have a builtin
     * for. The set is the same xsd literal datatypes
     * {@link LiteralClassPicker} recognises.
     */
    private static DataType dataTypeFor(String iri)
    {
        return switch(iri)
        {
            case "http://www.w3.org/2001/XMLSchema#integer" -> BuiltinDataTypes.xsdIntegerType;
            case "http://www.w3.org/2001/XMLSchema#int" -> BuiltinDataTypes.xsdIntType;
            case "http://www.w3.org/2001/XMLSchema#long" -> BuiltinDataTypes.xsdLongType;
            case "http://www.w3.org/2001/XMLSchema#short" -> BuiltinDataTypes.xsdShortType;
            case "http://www.w3.org/2001/XMLSchema#decimal" -> BuiltinDataTypes.xsdDecimalType;
            case "http://www.w3.org/2001/XMLSchema#double" -> BuiltinDataTypes.xsdDoubleType;
            case "http://www.w3.org/2001/XMLSchema#float" -> BuiltinDataTypes.xsdFloatType;
            case "http://www.w3.org/2001/XMLSchema#boolean" -> BuiltinDataTypes.xsdBooleanType;
            case "http://www.w3.org/2001/XMLSchema#string" -> BuiltinDataTypes.xsdStringType;
            default -> null;
        };
    }


    private static ConstantIriMapping graphMapping(String iri)
    {
        return iri == null ? null : new ConstantIriMapping(new IRI(iri));
    }


    private static List<Column> templateColumns(String template) throws R2RMLUnsupportedException
    {
        List<String> names = IriClassPicker.extractTemplateColumns(template);
        List<Column> cols = new ArrayList<>(names.size());
        for(String n : names)
            cols.add(new TableColumn(n));
        return cols;
    }


    /**
     * Resolves a parsed {@link LogicalTable} to an engine {@link Table}.
     */
    static Table resolveTable(LogicalTable logicalTable) throws R2RMLParseException
    {
        return switch(logicalTable)
        {
            case LogicalTable.BaseTableName(String tableName) -> parseTableRef(tableName);
            case LogicalTable.SqlQuery sq -> throw new R2RMLUnsupportedException(
                    "rr:sqlQuery-backed logical tables are not yet supported: the engine has no "
                            + "query-backed table primitive to translate the SQL view into (see PHASE1.md)");
        };
    }


    static Table parseTableRef(String tableName) throws R2RMLSyntaxException
    {
        if(tableName == null || tableName.isEmpty())
            throw new R2RMLSyntaxException("rr:tableName is empty");

        int dot = tableName.indexOf('.');
        if(dot < 0)
            return new Table(tableName);

        String schema = tableName.substring(0, dot);
        String table = tableName.substring(dot + 1);

        if(schema.isEmpty() || table.isEmpty())
            throw new R2RMLSyntaxException("malformed rr:tableName '" + tableName + "'");

        return new Table(schema, table);
    }
}
