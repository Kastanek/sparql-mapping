package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * Parsed representation of {@code rr:predicateObjectMap [ rr:predicate <P>; rr:objectMap ... ]}.
 *
 * @param predicateMaps the predicate maps (one per {@code rr:predicate} /
 *                   {@code rr:predicateMap}), each a constant IRI, a template
 *                   or a column generating IRIs; at least one
 * @param objects    parsed object maps (one per {@code rr:objectMap} /
 *                   {@code rr:object}); at least one
 * @param graphMaps  the graph maps of the predicate-object map (one per {@code rr:graph} /
 *                   {@code rr:graphMap}); the constant {@code rr:defaultGraph}
 *                   denotes the default graph. Per R2RML section 11.1 the emitted triples go
 *                   into the <em>union</em> of these graphs and the subject
 *                   map's graphs (not an override).
 */
public record PredicateObjectMap(List<TermSource> predicateMaps, List<ObjectMapSpec> objects,
        List<TermSource> graphMaps)
{
    public PredicateObjectMap
    {
        if(predicateMaps.isEmpty())
            throw new IllegalArgumentException("PredicateObjectMap requires at least one predicate");
        if(objects.isEmpty())
            throw new IllegalArgumentException("PredicateObjectMap requires at least one object map");

        predicateMaps = TermSource.requireIriMaps(predicateMaps, "predicate map");
        graphMaps = TermSource.requireIriMaps(graphMaps, "graph map");
    }
}
