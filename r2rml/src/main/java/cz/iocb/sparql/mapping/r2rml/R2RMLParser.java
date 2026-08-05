package cz.iocb.sparql.mapping.r2rml;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.jena.langtagx.LangTagX;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.rdf.model.StmtIterator;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.riot.RiotException;
import cz.iocb.sparql.mapping.r2rml.model.JoinCondition;
import cz.iocb.sparql.mapping.r2rml.model.LogicalTable;
import cz.iocb.sparql.mapping.r2rml.model.ObjectMapSpec;
import cz.iocb.sparql.mapping.r2rml.model.PredicateObjectMap;
import cz.iocb.sparql.mapping.r2rml.model.SubjectMap;
import cz.iocb.sparql.mapping.r2rml.model.TermType;
import cz.iocb.sparql.mapping.r2rml.model.TriplesMap;


/**
 * Parses an R2RML Turtle document into immutable {@link TriplesMap} POJOs mirroring R2RML specification.
 *
 * <p>The parser does unsupported-construct detection through {@link #scanForUnsupported})
 * 
 */
final class R2RMLParser
{
    List<TriplesMap> parse(InputStream r2rmlTurtle) throws R2RMLParseException
    {
        return parse(r2rmlTurtle, R2RMLLoader.DEFAULT_BASE_IRI);
    }


    /** Parses Turtle using {@code documentBaseIri} for relative IRIs. */
    List<TriplesMap> parse(InputStream r2rmlTurtle, String documentBaseIri) throws R2RMLParseException
    {
        Model model = ModelFactory.createDefaultModel();

        try
        {
            RDFDataMgr.read(model, r2rmlTurtle, documentBaseIri, Lang.TURTLE);
        }
        catch(RiotException e)
        {
            throw new R2RMLSyntaxException("invalid R2RML Turtle: " + e.getMessage(), e);
        }

        return parse(model);
    }


    List<TriplesMap> parse(Model model) throws R2RMLParseException
    {
        scanInverseExpressions(model);
        scanForUnsupported(model);
        scanForMalformedLogicalTable(model);

        return collectTriplesMaps(model);
    }


    /** Validates and ignores optional {@code rr:inverseExpression} hints. */
    private void scanInverseExpressions(Model model) throws R2RMLSyntaxException
    {
        StmtIterator it = model.listStatements(null, R2RMLVocab.inverseExpression, (RDFNode) null);
        try
        {
            while(it.hasNext())
            {
                Statement s = it.next();
                Resource owner = s.getSubject();

                if(!s.getObject().isLiteral())
                    throw new R2RMLSyntaxException(
                            "rr:inverseExpression must be a literal (subject: " + owner + ")");

                if(s.getObject().asLiteral().getLexicalForm().isBlank())
                    throw new R2RMLSyntaxException(
                            "rr:inverseExpression must not be empty (subject: " + owner + ")");

                // R2RML 7.7 permits it only on column- or template-valued term maps.
                if(!owner.hasProperty(R2RMLVocab.column) && !owner.hasProperty(R2RMLVocab.template))
                    throw new R2RMLSyntaxException("rr:inverseExpression requires a column-valued or "
                            + "template-valued term map (subject: " + owner + ")");

                singleStatement(owner, R2RMLVocab.inverseExpression);
            }
        }
        finally
        {
            it.close();
        }
    }


    private void scanForUnsupported(Model model) throws R2RMLUnsupportedException
    {
        // Non-constant graph maps — engine QuadMapping only supports constant
        // graphs. A graphMap node with rr:template or rr:column instead of
        // rr:constant is a non-constant graph map.
        StmtIterator it = model.listStatements(null, R2RMLVocab.graphMap, (RDFNode) null);
        try
        {
            while(it.hasNext())
            {
                Statement s = it.next();
                RDFNode v = s.getObject();

                if(!v.isResource())
                    continue;

                Resource g = v.asResource();
                if((g.hasProperty(R2RMLVocab.template) || g.hasProperty(R2RMLVocab.column))
                        && !model.contains(null, R2RMLVocab.objectMap, s.getSubject()))
                    throw new R2RMLUnsupportedException(
                            "non-constant rr:graphMap (rr:template / rr:column) is not supported (subject: "
                                    + s.getSubject() + ")");
            }
        }
        finally
        {
            it.close();
        }
    }


    private void scanForMalformedLogicalTable(Model model) throws R2RMLSyntaxException
    {
        StmtIterator it = model.listStatements(null, R2RMLVocab.logicalTable, (RDFNode) null);
        try
        {
            while(it.hasNext())
            {
                Statement s = it.next();
                RDFNode v = s.getObject();

                if(!v.isResource())
                    throw new R2RMLSyntaxException("rr:logicalTable must reference a resource (subject: "
                            + s.getSubject() + ")");

                Resource lt = v.asResource();

                boolean hasTableName = lt.hasProperty(R2RMLVocab.tableName);
                boolean hasSqlQuery = lt.hasProperty(R2RMLVocab.sqlQuery);

                if(!hasTableName && !hasSqlQuery)
                    throw new R2RMLSyntaxException(
                            "rr:logicalTable is missing rr:tableName or rr:sqlQuery (subject: " + s.getSubject() + ")");

                if(hasTableName && hasSqlQuery)
                    throw new R2RMLSyntaxException("rr:logicalTable must not specify both rr:tableName and rr:sqlQuery "
                            + "(subject: " + s.getSubject() + ")");
            }
        }
        finally
        {
            it.close();
        }
    }


    /** Finds triples maps from all defining properties, including malformed maps without a logical table. */
    private List<TriplesMap> collectTriplesMaps(Model model) throws R2RMLParseException
    {
        Set<Resource> tmSubjects = new HashSet<>();

        for(Property defining : List.of(R2RMLVocab.logicalTable, R2RMLVocab.subjectMap, R2RMLVocab.subject,
                R2RMLVocab.predicateObjectMap))
            collectSubjects(model, defining, null, tmSubjects);

        List<TriplesMap> tms = new ArrayList<>();
        for(Resource tm : tmSubjects)
            tms.add(parseTriplesMap(tm));
        return tms;
    }


    private static void collectSubjects(Model model, Property property, RDFNode value, Set<Resource> into)
    {
        StmtIterator it = model.listStatements(null, property, value);
        try
        {
            while(it.hasNext())
                into.add(it.next().getSubject());
        }
        finally
        {
            it.close();
        }
    }


    private TriplesMap parseTriplesMap(Resource tm) throws R2RMLParseException
    {
        if(!tm.hasProperty(R2RMLVocab.logicalTable))
            throw new R2RMLSyntaxException("triples map is missing rr:logicalTable (subject: " + tm + ")");

        Resource logicalTable = requiredResource(tm, R2RMLVocab.logicalTable, "rr:logicalTable");
        LogicalTable table = parseLogicalTable(logicalTable);

        SubjectMap subjectMap = parseSubjectMap(tm);

        List<PredicateObjectMap> poms = new ArrayList<>();
        StmtIterator it = tm.listProperties(R2RMLVocab.predicateObjectMap);
        try
        {
            while(it.hasNext())
            {
                Resource pom = resourceOf(it.next().getObject(), "rr:predicateObjectMap", tm);
                poms.add(parsePredicateObjectMap(pom));
            }
        }
        finally
        {
            it.close();
        }

        return new TriplesMap(tmId(tm), table, subjectMap, poms);
    }


    /**
     * Parses an {@code rr:logicalTable} node into a {@link LogicalTable}.
     * {@code rr:tableName} yields {@link LogicalTable.BaseTableName};
     * otherwise {@code rr:sqlQuery} (+ optional {@code rr:sqlVersion}) yields
     * {@link LogicalTable.SqlQuery}. {@link #scanForMalformedLogicalTable}
     * has already ensured at least one of the two is present.
     */
    private LogicalTable parseLogicalTable(Resource lt) throws R2RMLSyntaxException
    {
        if(lt.hasProperty(R2RMLVocab.tableName))
        {
            // rr:sqlVersion identifies the SQL dialect of an rr:sqlQuery view;
            // it is meaningless on a base table.
            if(lt.hasProperty(R2RMLVocab.sqlVersion))
                throw new R2RMLSyntaxException(
                        "rr:sqlVersion requires rr:sqlQuery (subject: " + lt + ")");

            return new LogicalTable.BaseTableName(requiredString(lt, R2RMLVocab.tableName, "rr:tableName"));
        }

        String query = requiredString(lt, R2RMLVocab.sqlQuery, "rr:sqlQuery");

        List<String> sqlVersions = new ArrayList<>();
        StmtIterator vit = lt.listProperties(R2RMLVocab.sqlVersion);
        try
        {
            while(vit.hasNext())
            {
                RDFNode ver = vit.next().getObject();
                if(!ver.isURIResource())
                    throw new R2RMLSyntaxException("rr:sqlVersion must be an IRI (subject: " + lt + ")");
                sqlVersions.add(ver.asResource().getURI());
            }
        }
        finally
        {
            vit.close();
        }

        return new LogicalTable.SqlQuery(query, sqlVersions);
    }


    private SubjectMap parseSubjectMap(Resource tm) throws R2RMLParseException
    {
        Resource sm = resolveMap(tm, R2RMLVocab.subjectMap, R2RMLVocab.subject, "rr:subjectMap");
        if(sm == null)
            throw new R2RMLSyntaxException("rr:subjectMap / rr:subject missing on " + tm);

        String template = optionalString(sm, R2RMLVocab.template);
        String column = optionalString(sm, R2RMLVocab.column);
        RDFNode constantNode = optionalNode(sm, R2RMLVocab.constant);

        String constantIri = null;
        if(constantNode != null)
        {
            if(!constantNode.isURIResource())
                throw new R2RMLSyntaxException(
                        "rr:subjectMap rr:constant must be an IRI (subject: " + sm + ")");
            constantIri = constantNode.asResource().getURI();
        }

        // rr:termType has no effect on constant-valued term maps (R2RML 7.4).
        TermType termType = constantIri != null ? TermType.IRI : parseTermType(sm, TermType.IRI);

        if(termType != TermType.IRI && termType != TermType.BLANK_NODE)
            throw new R2RMLSyntaxException(
                    "rr:subjectMap rr:termType must be rr:IRI or rr:BlankNode (subject: " + sm + ")");

        int sources = (template != null ? 1 : 0) + (column != null ? 1 : 0) + (constantIri != null ? 1 : 0);
        if(sources != 1)
            throw new R2RMLSyntaxException("rr:subjectMap must specify exactly one of rr:template, rr:column, "
                    + "rr:constant (subject: " + sm + ")");

        List<String> classes = new ArrayList<>();
        StmtIterator it = sm.listProperties(R2RMLVocab.rrClass);
        try
        {
            while(it.hasNext())
            {
                RDFNode c = it.next().getObject();
                if(!c.isURIResource())
                    throw new R2RMLSyntaxException("rr:class must be an IRI (subject: " + sm + ")");
                classes.add(c.asResource().getURI());
            }
        }
        finally
        {
            it.close();
        }

        List<String> graphIris = parseGraphs(sm);

        return new SubjectMap(termType, template, column, constantIri, classes, graphIris);
    }


    private PredicateObjectMap parsePredicateObjectMap(Resource pom) throws R2RMLParseException
    {
        // A predicate-object map may carry several predicate maps and several
        // object maps; the emitted triples are their cross product (R2RML §11.1).
        List<String> predicates = parsePredicates(pom);
        List<ObjectMapSpec> objects = parseObjectMaps(pom);
        List<String> graphIris = parseGraphs(pom);

        return new PredicateObjectMap(predicates, objects, graphIris);
    }


    /**
     * Collects every predicate IRI on {@code pom}, accepting both the shortcut
     * {@code rr:predicate <IRI>} and the verbose {@code rr:predicateMap [ rr:constant <IRI> ]}.
     * A predicate map is a general term map, so {@code rr:column} and
     * {@code rr:template} are valid R2RML — but the engine's predicate position
     * is a {@code ConstantIriMapping}, so they are reported as unsupported
     * rather than as malformed.
     */
    private List<String> parsePredicates(Resource pom) throws R2RMLParseException
    {
        List<String> predicates = new ArrayList<>();

        StmtIterator pit = pom.listProperties(R2RMLVocab.predicate);
        try
        {
            while(pit.hasNext())
            {
                RDFNode pn = pit.next().getObject();
                if(!pn.isURIResource())
                    throw new R2RMLSyntaxException("rr:predicate must be an IRI (subject: " + pom + ")");
                predicates.add(pn.asResource().getURI());
            }
        }
        finally
        {
            pit.close();
        }

        StmtIterator pmit = pom.listProperties(R2RMLVocab.predicateMap);
        try
        {
            while(pmit.hasNext())
            {
                Resource pm = resourceOf(pmit.next().getObject(), "rr:predicateMap", pom);

                if(pm.hasProperty(R2RMLVocab.column) || pm.hasProperty(R2RMLVocab.template))
                    throw new R2RMLUnsupportedException("non-constant rr:predicateMap (rr:column / rr:template) is "
                            + "not supported: the engine's predicate position is a constant IRI (subject: " + pm + ")");

                RDFNode cn = optionalNode(pm, R2RMLVocab.constant);
                if(cn == null)
                    throw new R2RMLSyntaxException("rr:predicateMap must specify exactly one of rr:constant, "
                            + "rr:column, rr:template (subject: " + pm + ")");
                if(!cn.isURIResource())
                    throw new R2RMLSyntaxException("rr:predicateMap rr:constant must be an IRI (subject: " + pm + ")");
                predicates.add(cn.asResource().getURI());
            }
        }
        finally
        {
            pmit.close();
        }

        if(predicates.isEmpty())
            throw new R2RMLSyntaxException(
                    "rr:predicateObjectMap requires rr:predicate or rr:predicateMap (subject: " + pom + ")");

        return predicates;
    }


    /**
     * Parses every object map on {@code pom} (verbose {@code rr:objectMap} and
     * shortcut {@code rr:object}). R2RML associates graph maps with subject maps
     * and predicate-object maps only, so an object-map-level {@code rr:graph} /
     * {@code rr:graphMap} is malformed rather than unsupported.
     */
    private List<ObjectMapSpec> parseObjectMaps(Resource pom) throws R2RMLParseException
    {
        List<Resource> omResources = resolveMaps(pom, R2RMLVocab.objectMap, R2RMLVocab.object, "rr:objectMap");
        if(omResources.isEmpty())
            throw new R2RMLSyntaxException(
                    "rr:predicateObjectMap missing rr:objectMap / rr:object (subject: " + pom + ")");

        List<ObjectMapSpec> objects = new ArrayList<>(omResources.size());
        for(Resource om : omResources)
        {
            if(om.hasProperty(R2RMLVocab.graph) || om.hasProperty(R2RMLVocab.graphMap))
                throw new R2RMLSyntaxException("rr:graph / rr:graphMap is not allowed on an object map; R2RML "
                        + "associates graph maps with subject maps and predicate-object maps only (subject: " + om
                        + ")");
            objects.add(parseObjectMap(om));
        }

        return objects;
    }


    private ObjectMapSpec parseObjectMap(Resource om) throws R2RMLParseException
    {
        boolean hasParent = om.hasProperty(R2RMLVocab.parentTriplesMap);

        if(hasParent)
        {
            // Ref-object map: predicate-object reference. Reject mixing with term sources.
            if(om.hasProperty(R2RMLVocab.template) || om.hasProperty(R2RMLVocab.column)
                    || om.hasProperty(R2RMLVocab.constant))
                throw new R2RMLSyntaxException("rr:parentTriplesMap cannot combine with rr:template / "
                        + "rr:column / rr:constant (subject: " + om + ")");

            Resource parentTm = requiredResource(om, R2RMLVocab.parentTriplesMap, "rr:parentTriplesMap");

            List<JoinCondition> joins = new ArrayList<>();
            StmtIterator it = om.listProperties(R2RMLVocab.joinCondition);
            try
            {
                while(it.hasNext())
                {
                    Resource jc = resourceOf(it.next().getObject(), "rr:joinCondition", om);
                    String c = requiredString(jc, R2RMLVocab.child, "rr:child");
                    String p = requiredString(jc, R2RMLVocab.parent, "rr:parent");
                    joins.add(new JoinCondition(c, p));
                }
            }
            finally
            {
                it.close();
            }

            return new ObjectMapSpec.RefObject(tmId(parentTm), joins);
        }

        String template = optionalString(om, R2RMLVocab.template);
        String column = optionalString(om, R2RMLVocab.column);
        RDFNode constantNode = optionalNode(om, R2RMLVocab.constant);

        String constantIri = null;
        String constantLiteralLex = null;
        String constantLiteralLang = null;
        String constantLiteralDatatype = null;

        if(constantNode != null)
        {
            if(constantNode.isURIResource())
            {
                constantIri = constantNode.asResource().getURI();
            }
            else if(constantNode.isLiteral())
            {
                Literal lit = constantNode.asLiteral();
                constantLiteralLex = lit.getLexicalForm();
                String lang = lit.getLanguage();
                constantLiteralLang = (lang != null && !lang.isEmpty()) ? lang : null;
                String dtype = lit.getDatatypeURI();
                // Plain literals show up as xsd:string in Jena — only carry the datatype
                // through if the user gave one other than xsd:string.
                if(dtype != null && !dtype.equals("http://www.w3.org/2001/XMLSchema#string")
                        && constantLiteralLang == null)
                    constantLiteralDatatype = dtype;
            }
            else
            {
                throw new R2RMLSyntaxException("rr:constant must be an IRI or literal (subject: " + om + ")");
            }
        }

        int sources = (template != null ? 1 : 0) + (column != null ? 1 : 0) + (constantIri != null ? 1 : 0)
                + (constantLiteralLex != null ? 1 : 0);
        if(sources != 1)
            throw new R2RMLSyntaxException("rr:objectMap must specify exactly one of rr:template, rr:column, "
                    + "rr:constant, rr:parentTriplesMap (subject: " + om + ")");

        boolean hasLiteralAnnotation = om.hasProperty(R2RMLVocab.datatype) || om.hasProperty(R2RMLVocab.language);
        TermType defaultTerm = (column != null || constantLiteralLex != null || hasLiteralAnnotation)
                ? TermType.LITERAL : TermType.IRI;
        // Constant-valued term maps derive their RDF term kind from rr:constant;
        // an rr:termType annotation on them is ignored by definition.
        TermType termType = constantIri != null ? TermType.IRI
                : constantLiteralLex != null ? TermType.LITERAL : parseTermType(om, defaultTerm);

        String datatypeIri = null;
        RDFNode dtNode = optionalNode(om, R2RMLVocab.datatype);
        if(dtNode != null)
        {
            if(!dtNode.isURIResource())
                throw new R2RMLSyntaxException("rr:datatype must be an IRI (subject: " + om + ")");
            datatypeIri = dtNode.asResource().getURI();
        }

        String language = optionalString(om, R2RMLVocab.language);

        if(language != null && !LangTagX.checkLanguageTag(language))
            throw new R2RMLSyntaxException(
                    "rr:language \"" + language + "\" is not a well-formed language tag (subject: " + om + ")");

        // Mutual exclusion + term-type compatibility (also enforced by TermObject's
        // canonical constructor — checking here lets us throw R2RMLSyntaxException
        // rather than IllegalArgumentException).
        if(language != null && datatypeIri != null)
            throw new R2RMLSyntaxException("rr:language and rr:datatype are mutually exclusive (subject: " + om + ")");

        if(language != null && termType != TermType.LITERAL)
            throw new R2RMLSyntaxException("rr:language requires rr:termType rr:Literal (subject: " + om + ")");

        if(datatypeIri != null && termType != TermType.LITERAL)
            throw new R2RMLSyntaxException("rr:datatype requires rr:termType rr:Literal (subject: " + om + ")");

        // Constant literal carrying its own type/lang — merge with any explicit
        // rr:datatype / rr:language (must match if both present).
        if(constantLiteralLex != null)
        {
            if(constantLiteralLang != null)
            {
                if(language != null && !language.equalsIgnoreCase(constantLiteralLang))
                    throw new R2RMLSyntaxException("rr:language disagrees with constant literal's language tag "
                            + "(subject: " + om + ")");
                language = constantLiteralLang;
                if(datatypeIri != null)
                    throw new R2RMLSyntaxException(
                            "rr:datatype with a language-tagged constant literal is invalid (subject: " + om + ")");
            }
            else if(constantLiteralDatatype != null)
            {
                if(datatypeIri != null && !datatypeIri.equals(constantLiteralDatatype))
                    throw new R2RMLSyntaxException("rr:datatype disagrees with constant literal's datatype "
                            + "(subject: " + om + ")");
                datatypeIri = constantLiteralDatatype;
            }
        }

        return new ObjectMapSpec.TermObject(termType, template, column, constantIri, constantLiteralLex, datatypeIri,
                language);
    }


    /**
     * Returns the verbose-form resource for a map property. If the verbose
     * form ({@code verbose} = {@code rr:subjectMap}/{@code rr:objectMap}/...)
     * is present it is returned as-is; otherwise, if the shortcut
     * ({@code shortcut} = {@code rr:subject}/{@code rr:object}/...) is present
     * an in-memory anonymous resource is synthesised carrying a single
     * {@code rr:constant} pointing at the shortcut value, so downstream
     * parsing handles both forms uniformly.
     */
    private static Resource resolveMap(Resource owner, Property verbose, Property shortcut, String name)
            throws R2RMLSyntaxException
    {
        Statement v = singleStatement(owner, verbose);
        Statement sc = singleStatement(owner, shortcut);

        if(v != null && sc != null)
            throw new R2RMLSyntaxException(
                    name + " and its shortcut must not both be present (subject: " + owner + ")");

        if(v != null)
        {
            if(!v.getObject().isResource())
                throw new R2RMLSyntaxException(name + " must reference a resource (subject: " + owner + ")");
            return v.getObject().asResource();
        }

        if(sc == null)
            return null;

        Resource synthetic = owner.getModel().createResource();
        synthetic.addProperty(R2RMLVocab.constant, sc.getObject());
        return synthetic;
    }


    /**
     * Like {@link #resolveMap} but collects <em>all</em> maps: every verbose
     * occurrence as-is, plus a synthesised {@code rr:constant} resource for each
     * shortcut occurrence. Used where the property is repeatable (object maps).
     */
    private static List<Resource> resolveMaps(Resource owner, Property verbose, Property shortcut, String name)
            throws R2RMLSyntaxException
    {
        List<Resource> maps = new ArrayList<>();

        StmtIterator v = owner.listProperties(verbose);
        try
        {
            while(v.hasNext())
            {
                RDFNode o = v.next().getObject();
                if(!o.isResource())
                    throw new R2RMLSyntaxException(name + " must reference a resource (subject: " + owner + ")");
                maps.add(o.asResource());
            }
        }
        finally
        {
            v.close();
        }

        StmtIterator sc = owner.listProperties(shortcut);
        try
        {
            while(sc.hasNext())
            {
                Resource synthetic = owner.getModel().createResource();
                synthetic.addProperty(R2RMLVocab.constant, sc.next().getObject());
                maps.add(synthetic);
            }
        }
        finally
        {
            sc.close();
        }

        return maps;
    }


    private static TermType parseTermType(Resource map, TermType default_) throws R2RMLSyntaxException
    {
        RDFNode tt = optionalNode(map, R2RMLVocab.termType);
        if(tt == null)
            return default_;

        if(!tt.isURIResource())
            throw new R2RMLSyntaxException("rr:termType must be an IRI (subject: " + map + ")");

        Resource r = tt.asResource();
        if(r.equals(R2RMLVocab.IRI))
            return TermType.IRI;
        if(r.equals(R2RMLVocab.Literal))
            return TermType.LITERAL;
        if(r.equals(R2RMLVocab.BlankNode))
            return TermType.BLANK_NODE;

        throw new R2RMLSyntaxException("unknown rr:termType <" + r.getURI() + "> (subject: " + map + ")");
    }


    /**
     * Collects every graph IRI declared on {@code owner}, accepting both the
     * shortcut {@code rr:graph <IRI>} and the verbose
     * {@code rr:graphMap [ rr:constant <IRI> ]} (non-constant {@code rr:graphMap}
     * is rejected earlier by {@link #scanForUnsupported}). Both are repeatable.
     * {@code rr:defaultGraph} is recorded as a {@code null} element. An empty
     * result means no graph map was given.
     */
    private static List<String> parseGraphs(Resource owner) throws R2RMLSyntaxException
    {
        List<String> graphs = new ArrayList<>();

        StmtIterator shortcut = owner.listProperties(R2RMLVocab.graph);
        try
        {
            while(shortcut.hasNext())
            {
                RDFNode g = shortcut.next().getObject();
                if(!g.isURIResource())
                    throw new R2RMLSyntaxException("rr:graph must be an IRI (subject: " + owner + ")");
                graphs.add(g.asResource().equals(R2RMLVocab.defaultGraph) ? null : g.asResource().getURI());
            }
        }
        finally
        {
            shortcut.close();
        }

        StmtIterator verbose = owner.listProperties(R2RMLVocab.graphMap);
        try
        {
            while(verbose.hasNext())
            {
                Resource gm = resourceOf(verbose.next().getObject(), "rr:graphMap", owner);
                RDFNode cn = optionalNode(gm, R2RMLVocab.constant);
                if(cn == null || !cn.isURIResource())
                    throw new R2RMLSyntaxException(
                            "rr:graphMap must contain rr:constant <IRI> (subject: " + gm + ")");
                graphs.add(cn.asResource().equals(R2RMLVocab.defaultGraph) ? null : cn.asResource().getURI());
            }
        }
        finally
        {
            verbose.close();
        }

        return graphs;
    }


    private static Resource requiredResource(Resource r, Property p, String name) throws R2RMLSyntaxException
    {
        Statement s = singleStatement(r, p);
        if(s == null || !s.getObject().isResource())
            throw new R2RMLSyntaxException(name + " missing or not a resource (subject: " + r + ")");
        return s.getObject().asResource();
    }


    private static String requiredString(Resource r, Property p, String name) throws R2RMLSyntaxException
    {
        Statement s = singleStatement(r, p);
        if(s == null || !s.getObject().isLiteral())
            throw new R2RMLSyntaxException(name + " missing or not a literal (subject: " + r + ")");
        return s.getString();
    }


    private static String optionalString(Resource r, Property p) throws R2RMLSyntaxException
    {
        Statement s = singleStatement(r, p);
        if(s == null)
            return null;
        if(!s.getObject().isLiteral())
            throw new R2RMLSyntaxException(p.getLocalName() + " must be a literal (subject: " + r + ")");
        return s.getString();
    }


    private static RDFNode optionalNode(Resource r, Property p) throws R2RMLSyntaxException
    {
        Statement s = singleStatement(r, p);
        return s == null ? null : s.getObject();
    }


    /**
     * Returns the single statement for a property that R2RML defines as
     * single-valued, or {@code null} if absent. A repeated single-valued property
     * (e.g. two {@code rr:template}s, two {@code rr:subjectMap}s, two
     * {@code rr:datatype}s) is a cardinality violation: rather than silently
     * pick an arbitrary one (Jena's {@link Resource#getProperty} does), it is
     * rejected as malformed R2RML.
     */
    private static Statement singleStatement(Resource r, Property p) throws R2RMLSyntaxException
    {
        StmtIterator it = r.listProperties(p);
        try
        {
            if(!it.hasNext())
                return null;

            Statement first = it.next();
            if(it.hasNext())
                throw new R2RMLSyntaxException(
                        "property " + p.getLocalName() + " must not be repeated (subject: " + r + ")");
            return first;
        }
        finally
        {
            it.close();
        }
    }


    /**
     * Narrows an {@link RDFNode} that occupies a resource-valued position to a
     * {@link Resource}, raising {@link R2RMLSyntaxException} — rather than letting
     * a raw Jena {@code ResourceRequiredException} escape the parser — when it is
     * a literal instead.
     */
    private static Resource resourceOf(RDFNode node, String name, Resource owner) throws R2RMLSyntaxException
    {
        if(!node.isResource())
            throw new R2RMLSyntaxException(name + " must reference a resource (subject: " + owner + ")");
        return node.asResource();
    }


    private static String tmId(Resource tm)
    {
        return tm.isAnon() ? "_:" + tm.getId().getLabelString() : tm.getURI();
    }
}
