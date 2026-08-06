package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;
import java.util.Objects;


/**
 * Parsed {@code rr:subjectMap}.
 *
 * <p>{@code source} is a template, column, or constant IRI. Literal constants
 * are valid only in object maps. {@code termType} is either
 * {@link TermType#IRI} (default) or {@link TermType#BLANK_NODE}.
 *
 * @param termType    {@link TermType#IRI} or {@link TermType#BLANK_NODE}
 * @param source      the subject term's template, column, or constant IRI source
 * @param classes     IRIs from any {@code rr:class} statements
 * @param graphIris   IRIs from any {@code rr:graph} / {@code rr:graphMap[rr:constant]}
 *                    statements; a {@code null} element denotes
 *                    {@code rr:defaultGraph}, and an empty list means no graph
 *                    map was given (also the default graph)
 */
public record SubjectMap(TermType termType, TermSource source, List<String> classes, List<String> graphIris)
{
    public SubjectMap
    {
        Objects.requireNonNull(source, "subject term source");

        if(termType != TermType.IRI && termType != TermType.BLANK_NODE)
            throw new IllegalArgumentException("SubjectMap termType must be IRI or BLANK_NODE, got " + termType);

        if(source instanceof TermSource.ConstantLiteral)
            throw new IllegalArgumentException("SubjectMap cannot use a literal constant");

        if(source instanceof TermSource.ConstantIri && termType != TermType.IRI)
            throw new IllegalArgumentException("a subject IRI constant requires IRI term type");
    }
}
