package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.Condition;
import cz.iocb.sparql.engine.database.Conditions;
import cz.iocb.sparql.engine.database.DatabaseSchema;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.database.VirtualTable;
import cz.iocb.sparql.engine.database.VirtualTableDefinition;
import cz.iocb.sparql.engine.mapping.ConstantIriMapping;
import cz.iocb.sparql.engine.mapping.ConstantMapping;
import cz.iocb.sparql.engine.mapping.JoinTableQuadMapping.JoinColumns;
import cz.iocb.sparql.engine.mapping.ParametrisedBlankNodeMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedIriMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedTermMapping;
import cz.iocb.sparql.engine.mapping.TermMapping;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.ClassRelations;
import cz.iocb.sparql.engine.mapping.classes.ResourceClass;
import cz.iocb.sparql.engine.mapping.classes.StrBlankNodeInSegmentClass;


/**
 * A source of quads before registration. The engine adds the rows of separate mappings together. Sources that
 * can produce the same quad must therefore be combined before a SPARQL pattern projects away any of its terms.
 */
record QuadSource(SourceTable table, Graph graph, TermMapping subject, TermMapping predicate, TermMapping object,
        SourceTable parent, JoinColumns join)
{
    /** A generated graph produces two branches, selected by comparison with rr:defaultGraph. */
    record Graph(TermMapping mapping, String selector)
    {
        static final Graph DEFAULT = new Graph(null, null);
        private static final String DEFAULT_IRI = R2RMLSql.stringLiteral(R2RMLVocab.defaultGraph.getURI());


        Conditions conditions(SparqlDatabaseConfiguration config, SourceTable table)
        {
            if(selector == null)
                return new Conditions(true);

            return mapping == null ? config.createAreEqualCondition(table, selector, DEFAULT_IRI)
                    : config.createAreNotEqualCondition(table, selector, DEFAULT_IRI);
        }


        String filter()
        {
            return selector == null ? "" : " WHERE " + selector + (mapping == null ? " = " : " <> ") + DEFAULT_IRI;
        }
    }


    QuadSource(SourceTable table, Graph graph, TermMapping subject, TermMapping predicate, TermMapping object)
    {
        this(table, graph, subject, predicate, object, null, null);
    }


    /** Connected components of possible overlap. A row-dependent predicate can connect several constant ones. */
    static void register(SparqlDatabaseConfiguration config, Set<QuadSource> sources)
            throws R2RMLUnsupportedException
    {
        Set<QuadSource> remaining = new LinkedHashSet<>(sources);
        int index = 0;
        while(!remaining.isEmpty())
        {
            List<QuadSource> group = new ArrayList<>();
            QuadSource first = remaining.iterator().next();
            remaining.remove(first);
            group.add(first);
            for(int i = 0; i < group.size(); i++)
            {
                QuadSource current = group.get(i);
                for(var iterator = remaining.iterator(); iterator.hasNext();)
                {
                    QuadSource other = iterator.next();
                    if(current.mayOverlap(config, other))
                    {
                        group.add(other);
                        iterator.remove();
                    }
                }
            }

            if(group.size() == 1 && first.canRegisterDirectly(config))
                first.registerDirectly(config);
            else
                registerUnion(config, group, new VirtualTable("r2rml_quads_" + index++));
        }
    }


    private boolean mayOverlap(ClassRelations relations, QuadSource other)
    {
        return compatible(relations, graph.mapping(), other.graph.mapping())
                && compatible(relations, predicate, other.predicate)
                && compatible(relations, subject, other.subject)
                && compatible(relations, object, other.object);
    }


    /** Only separate sources when the terms in at least one position cannot be equal. */
    private static boolean compatible(ClassRelations relations, TermMapping a, TermMapping b)
    {
        if(a == null || b == null)
            return a == b;
        if(a instanceof ConstantMapping && b instanceof ConstantMapping)
            return a.equals(b);
        if(kind(a) != kind(b))
            return false;

        // A constant IRI gets its class only when a request is available.
        if(a instanceof ConstantIriMapping || b instanceof ConstantIriMapping)
            return true;

        // The configuration records possible overlaps between integer templates, e.g. /a{n} and /a1{m}.
        return !ResourceClass.areDisjunct(relations, a.getResourceClass(null), b.getResourceClass(null));
    }


    private enum Kind { IRI, BLANK, LITERAL }


    private static Kind kind(TermMapping term)
    {
        if(term instanceof ConstantIriMapping || term instanceof ParametrisedIriMapping)
            return Kind.IRI;
        if(term instanceof ParametrisedBlankNodeMapping)
            return Kind.BLANK;
        return Kind.LITERAL;
    }


    private boolean canRegisterDirectly(SparqlDatabaseConfiguration config)
    {
        // The engine deduplicates a distinct mapping by the columns of the terms a query reads. FROM leaves out the
        // graph and a negated property path the predicate, so with a constant subject and object no column may remain
        // and the quad would repeat once per row. The union path projects it distinct instead, and an empty table
        // still gives none.
        if(join == null)
            return !(subject instanceof ConstantMapping && object instanceof ConstantMapping);

        // A direct join takes each term from one side. Scoping a parent blank node to a generated
        // graph needs both the graph from the child row and the value from the parent row.
        if(graph.mapping() != null && graph.selector() != null && kind(object) == Kind.BLANK)
            return false;

        // Equality after implicit conversion can collapse distinct parent keys, e.g. bigint to double precision, and so
        // can a collation of either column that ignores case. The key of the parent may use another collation.
        DatabaseSchema schema = config.getDatabaseSchema();
        for(int i = 0; i < join.getLeftColumns().size(); i++)
        {
            Column child = join.getLeftColumns().get(i);
            Column key = join.getRightColumns().get(i);
            if(!child.getType().equals(key.getType()) || !comparesByText(schema, table, child)
                    || !comparesByText(schema, parent, key))
                return false;
        }

        // Distinct rows on each side can still produce the same quad through different join keys.
        // A subject that identifies a child row and a unique parent lookup rule out that case.
        return !(subject instanceof ConstantMapping)
                && schema.isKey(table, Set.copyOf(subject.getColumns(null)))
                && schema.isKey(parent, Set.copyOf(join.getRightColumns()));
    }


    /**
     * Whether only identical strings of the column are equal, which holds for the default collation of a database and
     * for one that orders by code points. The schema does not tell which of the other collations are deterministic, so
     * none of them is trusted. A column without a collation passes.
     */
    private static boolean comparesByText(DatabaseSchema schema, SourceTable table, Column column)
    {
        return schema.getCollation(table, column) == null || schema.getForeignCollation(table, column) == null;
    }


    /**
     * Registers a lone source. The engine reads the {@code true} passed to {@code addQuadMapping} as a request to
     * remove duplicate rows over the columns of the terms, not as a promise that the rows are distinct already.
     */
    private void registerDirectly(SparqlDatabaseConfiguration config) throws R2RMLUnsupportedException
    {
        TermMapping g = graph.mapping();
        TermMapping s = scoped(subject, g);
        TermMapping o = scoped(object, g);
        Conditions filter = Conditions.and(graph.conditions(config, table), present(predicate));

        if(join == null)
            R2RMLTranslator.registerWithEngine("a quad mapping",
                    () -> config.addQuadMapping(table, g, s, predicate, o, filter, true));
        else
            R2RMLTranslator.registerWithEngine("a join mapping",
                    () -> config.addQuadMapping(List.of(table, parent), List.of(join), 0, g, 0, s, 0, predicate, 1, o,
                            List.of(filter, new Conditions(true)), List.of(true, true)));
    }


    /** The default graph uses segment zero. Every named graph uses its IRI and a space before the value. */
    private static TermMapping scoped(TermMapping term, TermMapping graph)
    {
        if(graph == null || kind(term) != Kind.BLANK)
            return term;

        String value = R2RMLSql.graphScopedValue(sql(graph), sql(term));
        return new ParametrisedBlankNodeMapping(new StrBlankNodeInSegmentClass(1), List.of(R2RMLSql.varchar(value)));
    }


    /** Project only RDF terms, leaving join keys behind. UNION compares the complete projected rows. */
    private static void registerUnion(SparqlDatabaseConfiguration config, List<QuadSource> group, VirtualTable table)
            throws R2RMLUnsupportedException
    {
        QuadSource first = group.getFirst();
        String query = String.join(" UNION ", group.stream().map(QuadSource::query).toList());
        if(group.size() == 1)
            query = "SELECT DISTINCT * FROM (" + query + ") AS joined";

        VirtualTableDefinition definition = new VirtualTableDefinition(query);
        for(QuadSource source : group)
        {
            if(source.table instanceof VirtualTable child)
                definition.addDependency(child);
            if(source.parent instanceof VirtualTable parent)
                definition.addDependency(parent);
        }

        TermMapping graph = first.graph.mapping() == null ? null : projected(definition, "g", Kind.IRI);
        TermMapping subject = scoped(projected(definition, "s", kind(first.subject)), graph);
        TermMapping predicate = projected(definition, "p", Kind.IRI);
        TermMapping object = scoped(projected(definition, "o", kind(first.object)), graph);
        R2RMLTranslator.registerWithEngine("virtual table " + table, () -> config.addVirtualTable(table, definition));
        R2RMLTranslator.registerWithEngine("a quad mapping",
                () -> config.addQuadMapping(table, graph, subject, predicate, object, present(predicate), false));
    }


    /**
     * The condition that a row has a predicate, without which it generates no triple (R2RML section 11.1). The engine
     * adds it for the terms a query reads, but a negated property path reads no predicate and accepts a null one.
     */
    private static Conditions present(TermMapping predicate)
    {
        Condition condition = new Condition();

        if(!(predicate instanceof ConstantMapping))
            for(Column column : predicate.getColumns(null))
                condition.addIsNotNull(column);

        return new Conditions(condition);
    }


    private static TermMapping projected(VirtualTableDefinition definition, String name, Kind kind)
    {
        TableColumn column = new TableColumn(name, kind == Kind.LITERAL ? SqlType.RDFBOX : SqlType.VARCHAR);
        definition.addColumn(column);
        definition.addNullableColumn(column);
        return switch(kind)
        {
            case IRI -> new ParametrisedIriMapping(BuiltinClasses.iri, List.of(column));
            case BLANK -> new ParametrisedBlankNodeMapping(new StrBlankNodeInSegmentClass(0), List.of(column));
            case LITERAL -> new ParametrisedTermMapping(BuiltinClasses.box, List.of(column));
        };
    }


    /**
     * Project one branch of the union. The child supplies the graph, subject and predicate. For a reference,
     * the parent supplies the object. Keep matching keys only in the inner queries so that two paths to the
     * same RDF terms compare equal when the outer query removes duplicates.
     */
    private String query()
    {
        String graphColumn = graph.mapping() == null ? "" : sql(graph.mapping()) + " AS g, ";
        String child = "SELECT " + graphColumn + sql(subject) + " AS s, " + sql(predicate) + " AS p";
        if(join == null)
            return child + ", " + sql(object) + " AS o FROM " + table + graph.filter();

        // Separate subqueries keep references to like-named columns unambiguous, also in self joins.
        String parentQuery = "SELECT " + sql(object) + " AS o";
        // ON only requires equality. USING would also need a common output type for each pair of keys.
        List<String> comparisons = new ArrayList<>();
        for(int i = 0; i < join.getLeftColumns().size(); i++)
        {
            String key = "k" + i;
            child += ", " + join.getLeftColumns().get(i) + " AS " + key;
            parentQuery += ", " + join.getRightColumns().get(i) + " AS " + key;
            comparisons.add("c." + key + " = r." + key);
        }

        return "SELECT " + (graph.mapping() == null ? "" : "g, ") + "s, p, o FROM (" + child + " FROM " + table
                + graph.filter() + ") AS c JOIN (" + parentQuery + " FROM " + parent + ") AS r ON "
                + String.join(" AND ", comparisons);
    }


    /** Use one representation per term kind so that e.g. typed and generated IRIs compare by their actual text. */
    private static String sql(TermMapping term)
    {
        if(term instanceof ConstantIriMapping iri)
            return R2RMLSql.stringLiteral(iri.getIri().getValue()) + " COLLATE \"C\"";

        List<Column> columns = term.getColumns(null);
        Column value = switch(kind(term))
        {
            case IRI -> term.getResourceClass(null).toGeneralClass(BuiltinClasses.iri, columns, true).getFirst();
            case BLANK -> columns.getFirst();
            case LITERAL -> term.getResourceClass(null).toGeneralClass(BuiltinClasses.box, columns, true).getFirst();
        };

        return kind(term) == Kind.LITERAL ? R2RMLSql.sql(value) : R2RMLSql.sql(R2RMLSql.varchar(R2RMLSql.sql(value)));
    }
}
