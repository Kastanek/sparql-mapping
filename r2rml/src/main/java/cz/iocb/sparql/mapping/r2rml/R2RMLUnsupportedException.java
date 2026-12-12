package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when the loader cannot execute a mapping. Examples include a table in another database,
 * {@code rr:datatype rdf:langString} or {@code rr:datatype rdf:dirLangString}, and registrations the engine refuses.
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
