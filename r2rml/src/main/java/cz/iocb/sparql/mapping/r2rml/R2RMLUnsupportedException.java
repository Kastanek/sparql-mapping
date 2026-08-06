package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when the R2RML Turtle document is well-formed but uses a construct the
 * loader does not yet support — e.g. {@code rr:sqlQuery}, a non-constant
 * {@code rr:graphMap} or {@code rr:predicateMap}, a catalog-qualified table
 * name, or a SQL {@code TIME} column.
 */
public class R2RMLUnsupportedException extends R2RMLParseException
{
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
