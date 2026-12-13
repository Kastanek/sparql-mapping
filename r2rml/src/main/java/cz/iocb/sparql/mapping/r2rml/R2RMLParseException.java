package cz.iocb.sparql.mapping.r2rml;

/**
 * The exceptions of loading an R2RML mapping: the mapping is not valid R2RML ({@link R2RMLSyntaxException}), does not
 * fit the database ({@link R2RMLSchemaException}), or cannot be executed ({@link R2RMLUnsupportedException}).
 */
public class R2RMLParseException extends Exception
{
    private static final long serialVersionUID = 1L;

    public R2RMLParseException(String message)
    {
        super(message);
    }

    public R2RMLParseException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
