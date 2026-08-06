package cz.iocb.sparql.mapping.r2rml.model;

import java.util.Objects;


/** The exactly-one value source shared by subject and object term maps. */
public sealed interface TermSource
{
    record Template(String value) implements TermSource
    {
        public Template
        {
            Objects.requireNonNull(value, "template value");
        }
    }


    record Column(String name) implements TermSource
    {
        public Column
        {
            Objects.requireNonNull(name, "column name");
        }
    }


    record ConstantIri(String iri) implements TermSource
    {
        public ConstantIri
        {
            Objects.requireNonNull(iri, "constant IRI");
        }
    }


    /** Datatype and language are the annotations carried by the RDF literal itself. */
    record ConstantLiteral(String lexicalForm, String datatypeIri, String language) implements TermSource
    {
        public ConstantLiteral
        {
            Objects.requireNonNull(lexicalForm, "constant literal lexical form");

            if(datatypeIri != null && language != null)
                throw new IllegalArgumentException("a constant literal cannot have both datatype and language");
        }
    }
}
