package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when the R2RML mapping is valid but uses a construct the loader cannot execute: a table of another database,
 * an {@code rr:datatype} of a language-tagged string, a referencing object map to blank-node subjects in a
 * row-dependent graph, or a mapping the engine refuses.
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
