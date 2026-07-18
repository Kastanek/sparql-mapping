package cz.iocb.sparql.mapping.r2rml;

import java.sql.Statement;
import java.util.List;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.ConstantColumn;
import cz.iocb.sparql.engine.mapping.classes.SimpleUserIriClass;
import cz.iocb.sparql.engine.parser.model.IRI;
import cz.iocb.sparql.engine.parser.model.triple.Node;


/** Identity IRI class for a column expression that already contains the complete generated IRI. */
final class GeneratedIriClass extends SimpleUserIriClass
{
    static final GeneratedIriClass INSTANCE = new GeneratedIriClass();


    private GeneratedIriClass()
    {
        super("r2rml:generated-iri", "varchar");
    }


    @Override
    public List<Column> toColumns(Statement statement, Node node)
    {
        return List.of(new ConstantColumn(((IRI) node).getValue(), "varchar"));
    }


    @Override
    public String getPrefix(List<Column> columns)
    {
        return null;
    }


    @Override
    public boolean match(Statement statement, IRI iri)
    {
        return true;
    }


    @Override
    public int getCheckCost()
    {
        return 100;
    }


    @Override
    protected Column generateFunction(Column parameter)
    {
        return parameter;
    }


    @Override
    protected Column generateInverseFunction(Column parameter, boolean check)
    {
        return parameter;
    }
}
