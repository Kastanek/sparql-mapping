package cz.iocb.sparql.mapping.r2rml.model;

/**
 * Parsed representation of {@code rr:predicateObjectMap [ rr:predicate <P>; rr:objectMap ... ]}.
 *
 * @param predicate predicate IRI
 * @param object    parsed object map
 * @param graphIri  IRI from POM-level {@code rr:graph} / {@code rr:graphMap[rr:constant]};
 *                  nullable. Overrides any subject-level {@code graphIri}.
 */
public record PredicateObjectMap(String predicate, ObjectMapSpec object, String graphIri)
{
}
