package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * Parsed representation of {@code rr:predicateObjectMap [ rr:predicate <P>; rr:objectMap ... ]}.
 *
 *
 * @param predicates predicate IRIs (one per {@code rr:predicate} /
 *                   {@code rr:predicateMap[rr:constant]}); at least one
 * @param objects    parsed object maps (one per {@code rr:objectMap} /
 *                   {@code rr:object}); at least one
 * @param graphIris  IRIs from any POM-level {@code rr:graph} /
 *                   {@code rr:graphMap[rr:constant]} statements; a {@code null}
 *                   element denotes {@code rr:defaultGraph}. Per §11.1 the
 *                   emitted triples go into the <em>union</em> of these graphs
 *                   and the subject map's graphs (not an override).
 */
public record PredicateObjectMap(List<String> predicates, List<ObjectMapSpec> objects, List<String> graphIris)
{
    public PredicateObjectMap
    {
        if(predicates.isEmpty())
            throw new IllegalArgumentException("PredicateObjectMap requires at least one predicate");
        if(objects.isEmpty())
            throw new IllegalArgumentException("PredicateObjectMap requires at least one object map");
    }
}
