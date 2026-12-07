package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when the mapping does not fit the database: it references a table or column that does not exist, or an R2RML
 * view the database rejects, or the database cannot be read.
 */
public class R2RMLSchemaException extends R2RMLParseException
{
    private static final long serialVersionUID = 1L;

    public R2RMLSchemaException(String message)
    {
        super(message);
    }

    public R2RMLSchemaException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
