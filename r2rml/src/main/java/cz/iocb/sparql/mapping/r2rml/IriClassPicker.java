package cz.iocb.sparql.mapping.r2rml;

import java.util.List;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.classes.UserIriClass;


/** Builds complete R2RML IRI expressions and exposes them through an identity IRI class. */
final class IriClassPicker
{
    record IriMapping(UserIriClass iriClass, List<Column> columns)
    {
    }


    private final ColumnTypeResolver columnTypes;
    private final String baseIri;


    IriClassPicker(ColumnTypeResolver columnTypes, String baseIri)
    {
        this.columnTypes = columnTypes;
        this.baseIri = baseIri;
    }


    IriMapping pick(Table table, String template) throws R2RMLParseException
    {
        R2RMLTemplate parsed = R2RMLTemplate.parse(template);
        ExpressionColumn value = parsed.toSql(table, columnTypes, true);
        return generated(resolveRelative(value));
    }


    IriMapping pickForColumn(Table table, String column) throws R2RMLParseException
    {
        String name = SqlIdentifiers.parseColumnName(column);
        String type = columnTypes.typeOf(table, name);
        String value = R2RMLTemplate.naturalLexicalSql(SqlIdentifiers.column(name).toString(), type);
        return generated(resolveRelative(new ExpressionColumn(value)));
    }


    private IriMapping generated(Column expression)
    {
        return new IriMapping(GeneratedIriClass.INSTANCE, List.of(expression));
    }


    private ExpressionColumn resolveRelative(Column value)
    {
        String sql = value.toString();
        String base = R2RMLTemplate.sqlString(baseIri);
        String expression = "CASE WHEN " + sql + " ~ '^[A-Za-z][A-Za-z0-9+.-]*:' THEN " + sql + " ELSE " + base
                + " || " + sql + " END";
        return new ExpressionColumn("(" + expression + ")::varchar");
    }
}
