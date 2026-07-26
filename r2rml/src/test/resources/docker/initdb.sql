-- Schema + data backing the R2RML end-to-end integration tests.
-- One schema `t`, with tables shaped to exercise every R2RML scenario the
-- engine can express (see the *IT test classes for the mapping per table).

create schema uuid;
create schema pgcrypto;
create schema sparql;

create extension "uuid-ossp" with schema uuid;
create extension "pgcrypto" with schema pgcrypto;
create extension "pgsparql";


create schema "t";


-- Every SQL column type, for natural SQL->XSD datatype mapping and
-- datatype/language overrides. c_opt is NULL on row 2 (NULL-skip case).
create table "t"."types"
(
  "id"        integer primary key,
  "c_smallint" smallint,
  "c_int"      integer,
  "c_bigint"   bigint,
  "c_numeric"  numeric(8,2),
  "c_real"     real,
  "c_double"   double precision,
  "c_bool"     boolean,
  "c_date"     date,
  "c_ts"       timestamp,
  "c_varchar"  varchar,
  "c_opt"      varchar
);

insert into "t"."types" values
  (1, 7, 42, 9000000000, 39.99, 1.5, 2.5, true,  date '1999-07-08', timestamp '1999-07-08 10:11:12', 'hello', 'present'),
  (2, 8, 43, 9000000001, 40.00, 2.5, 3.5, false, date '2001-01-02', timestamp '2001-01-02 03:04:05', 'world', null);


-- varchar primary key: varchar template subject, varchar blank-node subject,
-- rr:class shortcut, named-graph mappings.
create table "t"."book"
(
  "isbn"  varchar primary key,
  "title" varchar
);

insert into "t"."book" values
  ('isbn-1', 'Refactoring'),
  ('isbn-2', 'SICP');


-- Single-column referencing object map (emp.dept_id -> dept.id). Carol's
-- dept_id is NULL so her ex:department triple must be absent.
create table "t"."dept"
(
  "id"   integer primary key,
  "name" varchar
);

create table "t"."emp"
(
  "id"      integer primary key,
  "name"    varchar,
  "dept_id" integer references "t"."dept"("id")
);

insert into "t"."dept" values
  (10, 'Engineering'),
  (20, 'Sales');

insert into "t"."emp" values
  (1, 'Alice', 10),
  (2, 'Bob',   20),
  (3, 'Carol', null);


-- Multi-column referencing object map (cell.row_id/col_id -> coord.r/c).
-- Cell 102 references (9,9), which is absent from coord -> no triple.
create table "t"."coord"
(
  "id"    integer primary key,
  "r"     integer,
  "c"     integer,
  "label" varchar,
  unique ("r", "c")
);

create table "t"."cell"
(
  "id"     integer primary key,
  "row_id" integer,
  "col_id" integer,
  "val"    varchar
);

insert into "t"."coord" values
  (1, 1, 1, 'A'),
  (2, 1, 2, 'B');

insert into "t"."cell" values
  (100, 1, 1, 'x'),
  (101, 1, 2, 'y'),
  (102, 9, 9, 'z');


-- Column-as-IRI object map (rr:column + rr:termType rr:IRI).
create table "t"."iri_vals"
(
  "id"  integer primary key,
  "uri" varchar
);

insert into "t"."iri_vals" values
  (1, 'http://example.com/thing/1'),
  (2, 'http://example.com/thing/2');


-- Empty table: a mapping over it must yield zero triples.
create table "t"."empty"
(
  "id"   integer primary key,
  "name" varchar
);


-- Values from the R2RML IRI-safe template examples (section 7.3).
create table "t"."template_values"
(
  "id"    integer primary key,
  "value" varchar
);

insert into "t"."template_values" values
  (1, 'Hello World!'),
  (2, '2011-08-23T22:17:00Z'),
  (3, '葉篤正'),
  (4, '~A_17.1-2'),
  (5, ''),
  (6, null);


-- Delimited identifiers exercise dots, spaces, and escaped double quotes.
create schema "quoted.schema";
create table "quoted.schema"."Table.With.Dot"
(
  "Identifier ""quoted""" varchar primary key,
  "Value Column" varchar
);

insert into "quoted.schema"."Table.With.Dot" values ('row-1', 'quoted value');


create schema "example1";

create table "example1"."DEPT"
(
  "DEPTNO" integer primary key,
  "DNAME"  varchar(30),
  "LOC"    varchar(100)
);

create table "example1"."EMP"
(
  "EMPNO"  integer primary key,
  "ENAME"  varchar(100),
  "JOB"    varchar(20),
  "DEPTNO" integer references "example1"."DEPT"("DEPTNO")
);

insert into "example1"."DEPT" values (10, 'APPSERVER', 'NEW YORK');
insert into "example1"."EMP" values (7369, 'SMITH', 'CLERK', 10);


create schema "example2";

create table "example2"."EMP"
(
  "EMPNO"  integer primary key,
  "ENAME"  varchar(100),
  "JOB"    varchar(20)
);

create table "example2"."DEPT"
(
  "DEPTNO" integer primary key,
  "DNAME"  varchar(30),
  "LOC"    varchar(100)
);

create table "example2"."EMP2DEPT"
(
  "EMPNO"  integer references "example2"."EMP"("EMPNO"),
  "DEPTNO" integer references "example2"."DEPT"("DEPTNO"),
  primary key ("EMPNO", "DEPTNO")
);

insert into "example2"."EMP" values (7369, 'SMITH', 'CLERK');
insert into "example2"."EMP" values (7370, 'SMITH', 'NIGHTGUARD');
insert into "example2"."EMP" values (7400, 'JONES', 'ENGINEER');

insert into "example2"."DEPT" values (10, 'APPSERVER', 'NEW YORK');
insert into "example2"."DEPT" values (20, 'RESEARCH', 'BOSTON');

insert into "example2"."EMP2DEPT" values (7369, 10);
insert into "example2"."EMP2DEPT" values (7370, 20);
insert into "example2"."EMP2DEPT" values (7400, 10);
