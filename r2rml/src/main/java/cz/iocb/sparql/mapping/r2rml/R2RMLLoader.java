package cz.iocb.sparql.mapping.r2rml;

import java.io.InputStream;
import java.sql.SQLException;
import javax.sql.DataSource;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;



/**
 * Loads an R2RML mapping document and produces a {@link SparqlDatabaseConfiguration}
 * usable by the IDSM SPARQL engine.
 *
 * <p>Scope and behaviour are defined in {@code /PHASE1.md} at the workspace root.
 */
public class R2RMLLoader
{
    /**
     * Translate an R2RML mapping into an engine configuration.
     *
     * @param service     service IRI; may be null
     * @param datasource  live JDBC pool — required for schema introspection while
     *                    picking IRI classes / datatypes
     * @param r2rmlTurtle R2RML mapping document in Turtle syntax
     * @return a configured {@link SparqlDatabaseConfiguration}
     * @throws SQLException          on database errors while introspecting the schema
     * @throws R2RMLParseException   on syntactically invalid or unsupported R2RML
     */
    public SparqlDatabaseConfiguration load(String service, DataSource datasource, InputStream r2rmlTurtle)
            throws SQLException, R2RMLParseException
    {
        throw new UnsupportedOperationException("R2RMLLoader is a skeleton; implementation pending");
    }
}
