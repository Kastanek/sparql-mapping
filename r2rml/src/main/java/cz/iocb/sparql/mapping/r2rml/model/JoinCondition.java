package cz.iocb.sparql.mapping.r2rml.model;

/**
 * One {@code rr:joinCondition [ rr:child "CC"; rr:parent "PC" ]} pair.
 */
public record JoinCondition(String childColumn, String parentColumn)
{
}
