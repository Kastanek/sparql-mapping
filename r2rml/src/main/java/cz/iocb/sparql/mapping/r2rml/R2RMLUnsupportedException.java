package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when the R2RML Turtle document is well-formed but uses a construct the
 * loader cannot execute — a catalog-qualified table name, or a referencing
 * object map to blank-node subjects in a row-dependent graph.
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
