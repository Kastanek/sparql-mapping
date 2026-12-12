package cz.iocb.sparql.mapping.r2rml;

/** Thrown when the mapping document is not valid Turtle or not valid R2RML. */
public class R2RMLSyntaxException extends R2RMLParseException
{
    private static final long serialVersionUID = 1L;

    public R2RMLSyntaxException(String message)
    {
        super(message);
    }

    public R2RMLSyntaxException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
