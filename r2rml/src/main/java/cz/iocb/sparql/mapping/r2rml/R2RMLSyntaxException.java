package cz.iocb.sparql.mapping.r2rml;

/**
 * Thrown when the R2RML Turtle document cannot be parsed as RDF or is
 * structurally malformed (missing a required property such as
 * {@code rr:tableName} or {@code rr:sqlQuery} under {@code rr:logicalTable}).
 */
public class R2RMLSyntaxException extends R2RMLParseException
{
    // Throwable is Serializable; pinned so trivial edits don't break serialization compatibility (and to silence the linter).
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
