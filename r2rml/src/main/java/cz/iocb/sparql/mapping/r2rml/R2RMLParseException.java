package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when an R2RML mapping document is syntactically invalid, references
 * schema objects that don't exist, or uses constructs the engine does not
 * (yet) support.
 */
public class R2RMLParseException extends Exception
{
    // Throwable is Serializable; pinned so trivial edits don't break serialization compatibility (and to silence the linter).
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
