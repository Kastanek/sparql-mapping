package cz.iocb.sparql.mapping.r2rml;

import java.util.HashMap;
import java.util.Map;
import cz.iocb.sparql.engine.mapping.classes.DataType;
import cz.iocb.sparql.engine.mapping.classes.UserLiteralClass;
import cz.iocb.sparql.engine.parser.model.IRI;


/** Varchar-backed datatypes for IRIs without an engine built-in. */
final class UserDataTypes
{
    // UserLiteralClass.get cannot create two classes for the same datatype IRI.
    private static final Map<String, DataType> instances = new HashMap<>();


    private UserDataTypes()
    {
    }


    static synchronized DataType get(String datatypeIri)
    {
        return instances.computeIfAbsent(datatypeIri,
                iri -> new DataType(UserLiteralClass.get("varchar", "=", "<>", new IRI(iri)), lexicalForm -> lexicalForm));
    }
}
