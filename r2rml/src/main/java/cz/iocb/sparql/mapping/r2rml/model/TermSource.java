package cz.iocb.sparql.mapping.r2rml.model;


/** The value of a term map: a template, a column or a constant, in any position. */
public sealed interface TermSource
{
    record Template(String value) implements TermSource
    {
    }


    record Column(String name) implements TermSource
    {
    }


    record ConstantIri(String iri) implements TermSource
    {
    }


    /** A constant literal; the datatype and the language are those of the literal in the mapping. */
    record ConstantLiteral(String lexicalForm, String datatypeIri, String language) implements TermSource
    {
    }
}
