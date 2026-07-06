package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when the R2RML mapping references a table or column that does not
 * exist in the live database schema, or when the database cannot be queried
 * for schema metadata.
 */
public class R2RMLSchemaException extends R2RMLParseException
{
    // Throwable is Serializable; pinned so trivial edits don't break serialization compatibility (and to silence the linter).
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
