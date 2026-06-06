package cz.iocb.sparql.mapping.r2rml;

import java.util.HashMap;
import java.util.Map;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.DateConstantZoneClass;
import cz.iocb.sparql.engine.mapping.classes.LangStringConstantTagClass;
import cz.iocb.sparql.engine.mapping.classes.LiteralClass;


/**
 * Picks (and memoises) a {@link LiteralClass} for a {@code (table, column,
 * datatypeIri?, language?)} tuple.
 *
 * <p>The engine's {@code SimpleLiteralClass} instances each bind a single SQL
 * type (e.g. {@code xsd:integer} requires a {@code decimal} column,
 * {@code xsd:int} requires {@code int4}). The picker therefore drives off the
 * column's SQL type first and uses the requested xsd category only to pick
 * between same-SQL-type alternatives.
 *
 * <p>Decision tree:
 * <ol>
 *   <li>{@code language != null} → {@link LangStringConstantTagClass}.</li>
 *   <li>{@code datatypeIri != null} → integer / decimal / float / boolean /
 *       string family of the SQL column's matching class. An IRI that doesn't
 *       fit the column's SQL type (e.g. {@code xsd:boolean} on an int column)
 *       raises {@link R2RMLUnsupportedException}; an IRI from a family the
 *       engine can't represent (e.g. {@code xsd:gYear}) raises the same.</li>
 *   <li>Natural Mapping of SQL Values (W3C R2RML §10.2), constrained to the
 *       single-column engine classes. Date / time SQL types fall back to
 *       {@link BuiltinClasses#xsdString} because the engine's date/datetime
 *       classes require both a value column and a zone-offset column and the
 *       loader has only one column to bind.</li>
 * </ol>
 */
final class LiteralClassPicker
{
    private final ColumnTypeResolver columnTypes;
    private final Map<MemoKey, LiteralClass> memo = new HashMap<>();


    LiteralClassPicker(ColumnTypeResolver columnTypes)
    {
        this.columnTypes = columnTypes;
    }


    LiteralClass pick(Table table, String column, String datatypeIri, String language) throws R2RMLParseException
    {
        MemoKey key = new MemoKey(table, column, datatypeIri, language);
        LiteralClass cached = memo.get(key);
        if(cached != null)
            return cached;

        LiteralClass cls;

        if(language != null)
        {
            cls = LangStringConstantTagClass.get(language);
        }
        else if(datatypeIri != null)
        {
            String sqlType = columnTypes.typeOf(table, column);
            cls = resolveExplicit(datatypeIri, sqlType);
        }
        else
        {
            String sqlType = columnTypes.typeOf(table, column);
            cls = naturalMapping(sqlType);
        }

        memo.put(key, cls);
        return cls;
    }


    /**
     * Maps a user-supplied {@code rr:datatype} IRI to the engine class that
     * matches the column's SQL type. The xsd integer / decimal IRIs are
     * treated as compatible with any numeric SQL column — the engine class
     * chosen is whichever single-column literal class matches the SQL type.
     */
    static LiteralClass resolveExplicit(String iri, String sqlType) throws R2RMLUnsupportedException
    {
        IriFamily family = familyOf(iri);
        if(family == null)
            throw new R2RMLUnsupportedException("rr:datatype <" + iri + "> is not supported");

        LiteralClass natural = naturalMapping(sqlType);
        LiteralClass requested = family.engineClass();

        // Same engine class — happy path (e.g. xsd:int on int4).
        if(natural.equals(requested))
            return requested;

        // The xsd integer family (xsd:integer / int / long / short) is
        // representable by any integer-backed engine class. Accept the user's
        // IRI as long as the column is in the same family.
        if(family == IriFamily.INTEGER && isIntegerNatural(natural))
            return natural;

        if(family == IriFamily.DECIMAL && (natural.equals(BuiltinClasses.xsdDecimal)
                || isIntegerNatural(natural)))
            return BuiltinClasses.xsdDecimal;

        if(family == IriFamily.STRING)
            return BuiltinClasses.xsdString;

        throw new R2RMLUnsupportedException(
                "rr:datatype <" + iri + "> is not compatible with column SQL type '" + sqlType + "'");
    }


    private static boolean isIntegerNatural(LiteralClass cls)
    {
        return cls.equals(BuiltinClasses.xsdShort) || cls.equals(BuiltinClasses.xsdInt)
                || cls.equals(BuiltinClasses.xsdLong) || cls.equals(BuiltinClasses.xsdInteger);
    }


    /**
     * W3C R2RML §10.2 Natural Mapping — restricted to the single-column engine
     * classes whose SQL storage type matches the source column. SQL integers
     * map to the matching engine integer class (xsd:short / xsd:int / xsd:long)
     * rather than the catch-all xsd:integer because the engine's
     * {@code xsdInteger} class is backed by {@code decimal} storage and would
     * fail to read raw int columns.
     *
     * <p>SQL {@code date} maps to {@link DateConstantZoneClass} with the
     * engine's "unzoned" sentinel ({@link Integer#MIN_VALUE}) — that class is
     * single-column ({@code date}) so it composes with a plain
     * {@link cz.iocb.sparql.engine.database.TableColumn TableColumn} without
     * needing a synthetic zone column. SQL {@code timestamp}/{@code time}
     * variants are still rejected: the engine's matching single-column
     * datetime class is bound to {@code timestamptz} and naive
     * {@code timestamp} would need an SQL CAST.
     */
    static LiteralClass naturalMapping(String pgTypeName) throws R2RMLUnsupportedException
    {
        return switch(pgTypeName)
        {
            case "int2" -> BuiltinClasses.xsdShort;
            case "int4" -> BuiltinClasses.xsdInt;
            case "int8" -> BuiltinClasses.xsdLong;
            case "numeric", "decimal" -> BuiltinClasses.xsdDecimal;
            case "float4" -> BuiltinClasses.xsdFloat;
            case "float8" -> BuiltinClasses.xsdDouble;
            case "bool" -> BuiltinClasses.xsdBoolean;
            case "date" -> DateConstantZoneClass.get(Integer.MIN_VALUE);
            case "time", "timetz", "timestamp", "timestamptz" -> throw new R2RMLUnsupportedException(
                    "SQL type '" + pgTypeName + "' has no Plan B natural mapping "
                            + "(engine datetime classes need a 'timestamptz'-typed column and a known zone)");
            default -> BuiltinClasses.xsdString;
        };
    }


    private static final String XSD = "http://www.w3.org/2001/XMLSchema#";


    private enum IriFamily
    {
        INTEGER(BuiltinClasses.xsdInteger),
        DECIMAL(BuiltinClasses.xsdDecimal),
        DOUBLE(BuiltinClasses.xsdDouble),
        FLOAT(BuiltinClasses.xsdFloat),
        BOOLEAN(BuiltinClasses.xsdBoolean),
        STRING(BuiltinClasses.xsdString);

        private final LiteralClass engineClass;


        IriFamily(LiteralClass engineClass)
        {
            this.engineClass = engineClass;
        }


        LiteralClass engineClass()
        {
            return engineClass;
        }
    }


    private static IriFamily familyOf(String iri)
    {
        return switch(iri.startsWith(XSD) ? iri.substring(XSD.length()) : "")
        {
            case "integer", "int", "long", "short" -> IriFamily.INTEGER;
            case "decimal" -> IriFamily.DECIMAL;
            case "double" -> IriFamily.DOUBLE;
            case "float" -> IriFamily.FLOAT;
            case "boolean" -> IriFamily.BOOLEAN;
            case "string" -> IriFamily.STRING;
            default -> null;
        };
    }


    private record MemoKey(Table table, String column, String datatypeIri, String language)
    {
    }
}
