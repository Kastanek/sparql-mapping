package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when the R2RML Turtle document is well-formed but uses a construct
 * the loader does not yet support — e.g. {@code rr:sqlQuery},
 * {@code rr:inverseExpression}, non-constant {@code rr:graphMap}, or
 * catalog-qualified table names.
 */
public class R2RMLUnsupportedException extends R2RMLParseException
{
    // Throwable is Serializable; pinned so trivial edits don't break serialization compatibility.
    private static final long serialVersionUID = 1L;

    public R2RMLUnsupportedException(String message)
    {
        super(message);
    }

    public R2RMLUnsupportedException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
