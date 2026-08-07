package cz.iocb.sparql.mapping.r2rml;

import static cz.iocb.sparql.engine.mapping.classes.ResultTag.LITERAL;
import static cz.iocb.sparql.engine.mapping.classes.ResultTag.TYPE;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.ConstantColumn;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.mapping.classes.LiteralClass;
import cz.iocb.sparql.engine.mapping.classes.ResourceClass;
import cz.iocb.sparql.engine.parser.model.expression.Literal;
import cz.iocb.sparql.engine.parser.model.triple.Node;


/** Preserves an R2RML lexical form alongside its engine-native literal value. */
final class LexicalLiteralClass extends LiteralClass
{
    private static final Map<LiteralClass, LexicalLiteralClass> instances = new IdentityHashMap<>();

    private final LiteralClass generalClass;


    private LexicalLiteralClass(LiteralClass generalClass)
    {
        super("r2rmllex$" + generalClass.getName(), sqlTypes(generalClass), List.of(LITERAL, TYPE),
                generalClass.getTypeIri());
        this.generalClass = generalClass;
    }


    static synchronized LexicalLiteralClass get(LiteralClass literalClass)
    {
        LiteralClass general = (LiteralClass) literalClass.getGeneralClass();
        return instances.computeIfAbsent(general, LexicalLiteralClass::new);
    }


    private static List<String> sqlTypes(LiteralClass generalClass)
    {
        List<String> types = new ArrayList<>(generalClass.getColumnCount() + 1);
        types.add("varchar");
        types.addAll(generalClass.getSqlTypes());
        return List.copyOf(types);
    }


    private List<Column> withLexical(Column lexical, List<Column> generalColumns)
    {
        List<Column> columns = new ArrayList<>(generalColumns.size() + 1);
        columns.add(lexical);
        columns.addAll(generalColumns);
        return columns;
    }


    private List<Column> generalColumns(List<Column> columns)
    {
        return columns.subList(1, columns.size());
    }


    private Column canonicalLexical(List<Column> columns)
    {
        Column result = generalClass.toResult(columns).get(0);
        String code = result.toString();
        String iri = getTypeIri().getValue();

        if(iri.endsWith("#boolean"))
            code = "(CASE WHEN " + code + " THEN 'true' WHEN NOT " + code + " THEN 'false' END)";
        else if(iri.endsWith("#double") || iri.endsWith("#float"))
            code = "(CASE WHEN " + code + " = 'Infinity'::float8 THEN 'INF' WHEN " + code
                    + " = '-Infinity'::float8 THEN '-INF' WHEN " + code + " = 'NaN'::float8 THEN 'NaN' ELSE ("
                    + code + ")::varchar END)";
        else
            code = "(" + code + ")::varchar";

        return new ExpressionColumn(code);
    }


    @Override
    public ResourceClass getGeneralClass()
    {
        return generalClass;
    }


    @Override
    public List<Column> toColumns(Node node)
    {
        Literal literal = (Literal) node;
        return withLexical(new ConstantColumn(literal.getStringValue(), "varchar"), generalClass.toColumns(node));
    }


    @Override
    public List<Column> fromGeneralClass(List<Column> columns)
    {
        return withLexical(canonicalLexical(columns), columns);
    }


    @Override
    public List<Column> toGeneralClass(List<Column> columns, boolean check)
    {
        return generalColumns(columns);
    }


    @Override
    public List<Column> fromExpression(Column column)
    {
        List<Column> parsed = generalClass.fromExpression(column);
        return withLexical(canonicalLexical(parsed), parsed);
    }


    @Override
    public Column toExpression(List<Column> columns)
    {
        return generalClass.toExpression(generalColumns(columns));
    }


    @Override
    public List<Column> fromBoxedExpression(Column column, boolean check)
    {
        List<Column> parsed = generalClass.fromBoxedExpression(column, check);
        return withLexical(canonicalLexical(parsed), parsed);
    }


    @Override
    public Column toBoxedExpression(List<Column> columns)
    {
        return new ExpressionColumn("sparql.rdfbox_create_from_typedliteral(" + columns.get(0) + "::varchar, '"
                + getTypeIri().getValue().replace("'", "''") + "'::varchar)");
    }


    @Override
    public Column toExpression(Statement statement, Node node)
    {
        return generalClass.toExpression(statement, node);
    }


    @Override
    public List<Column> toResult(List<Column> columns)
    {
        String type = getTypeIri().getValue().replace("'", "''");
        String typeColumn = "CASE WHEN " + columns.get(0) + " IS NOT NULL THEN '" + type + "'::varchar END";
        return List.of(new ExpressionColumn(columns.get(0) + "::varchar"), new ExpressionColumn(typeColumn));
    }


    @Override
    public String fromGeneralExpression(String code)
    {
        return generalClass.fromGeneralExpression(code);
    }


    @Override
    public String toGeneralExpression(String code)
    {
        return generalClass.toGeneralExpression(code);
    }


    @Override
    public String toBoxedExpression(String code)
    {
        return generalClass.toBoxedExpression(code);
    }


    @Override
    public String toUnboxedExpression(String code, boolean check)
    {
        return generalClass.toUnboxedExpression(code, check);
    }
}
