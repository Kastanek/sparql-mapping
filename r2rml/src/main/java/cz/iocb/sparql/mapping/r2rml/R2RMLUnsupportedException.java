package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when the R2RML Turtle document is well-formed but uses a construct
 * the Phase 1 (Plan A) loader does not yet support — e.g. {@code rr:sqlQuery},
 * {@code rr:datatype}, {@code rr:graphMap}, blank-node term types, multi-column
 * IRI templates.
 */
public class R2RMLUnsupportedException extends R2RMLParseException
{
    // Throwable is Serializable; pinned so trivial edits don't break serialization compatibility (and to silence the linter).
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
