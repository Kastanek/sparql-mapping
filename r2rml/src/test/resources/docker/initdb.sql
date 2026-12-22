-- Test data of the integration tests (schema t).

create schema uuid;
create schema pgcrypto;
create schema sparql;

create extension "uuid-ossp" with schema uuid;
create extension "pgcrypto" with schema pgcrypto;
create extension "pgsparql";


create schema "t";


-- One column per SQL type, for natural mappings and overrides; c_opt is NULL in row 2.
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
  "c_opt"      varchar,
  "c_integer_lex" varchar,
  "c_bad_hex"  varchar
);

insert into "t"."types" values
  (1, 7, 42, 9000000000, 39.99, 1.5, 2.5, true,  date '1999-07-08', timestamp '1999-07-08 10:11:12',
   'hello', 'present', '01', 'GG'),
  (2, 8, 43, 9000000001, 40.00, 2.5, 3.5, false, date '2001-01-02', timestamp '2001-01-02 03:04:05',
   'world', null, '2', '00');


-- varchar primary key: varchar subjects, rr:class, named graphs.
create table "t"."book"
(
  "isbn"  varchar primary key,
  "title" varchar
);

insert into "t"."book" values
  ('isbn-1', 'Refactoring'),
  ('isbn-2', 'SICP');


-- Single-column join emp.dept_id -> dept.id; Carol's dept_id is NULL.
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


-- Two-column join cell.row_id/col_id -> coord.r/c; cell 102 references the missing (9,9).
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


-- IRI-valued column.
create table "t"."iri_vals"
(
  "id"  integer primary key,
  "uri" varchar
);

insert into "t"."iri_vals" values
  (1, 'http://example.com/thing/1'),
  (2, 'http://example.com/thing/2');


-- Empty table.
create table "t"."empty"
(
  "id"   integer primary key,
  "name" varchar
);


-- Values of the IRI-safe template examples (R2RML 7.3).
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


-- Delimited identifiers with dots, spaces and double quotes.
create schema "quoted.schema";
create table "quoted.schema"."Table.With.Dot"
(
  "Identifier ""quoted""" varchar primary key,
  "Value Column" varchar
);

insert into "quoted.schema"."Table.With.Dot" values ('row-1', 'quoted value');


create schema "example1";

create table "example1"."dept"
(
  "deptno" integer primary key,
  "dname"  varchar(30),
  "loc"    varchar(100)
);

create table "example1"."emp"
(
  "empno"  integer primary key,
  "ename"  varchar(100),
  "job"    varchar(20),
  "deptno" integer references "example1"."dept"("deptno")
);

insert into "example1"."dept" values (10, 'APPSERVER', 'NEW YORK');
insert into "example1"."emp" values (7369, 'SMITH', 'CLERK', 10);


create schema "example2";

create table "example2"."emp"
(
  "empno"  integer primary key,
  "ename"  varchar(100),
  "job"    varchar(20)
);

create table "example2"."dept"
(
  "deptno" integer primary key,
  "dname"  varchar(30),
  "loc"    varchar(100)
);

create table "example2"."emp2dept"
(
  "empno"  integer references "example2"."emp"("empno"),
  "deptno" integer references "example2"."dept"("deptno"),
  primary key ("empno", "deptno")
);

insert into "example2"."emp" values (7369, 'SMITH', 'CLERK');
insert into "example2"."emp" values (7370, 'SMITH', 'NIGHTGUARD');
insert into "example2"."emp" values (7400, 'JONES', 'ENGINEER');

insert into "example2"."dept" values (10, 'APPSERVER', 'NEW YORK');
insert into "example2"."dept" values (20, 'RESEARCH', 'BOSTON');

insert into "example2"."emp2dept" values (7369, 10);
insert into "example2"."emp2dept" values (7370, 20);
insert into "example2"."emp2dept" values (7400, 10);


-- Logical-table resolution fixtures (R2RML 5.1).
create view "t"."book_view" as
  select "isbn", upper("title") as "title" from "t"."book";


-- The same name in two schemas makes default-schema resolution observable.
create table "public"."unqualified"
(
  "id"    integer primary key,
  "label" varchar
);

insert into "public"."unqualified" values (1, 'from public');

create table "t"."unqualified"
(
  "id"          integer primary key,
  "only_in_t"   varchar
);

insert into "t"."unqualified" values (1, 'from t');


-- The decoy exposes an unescaped '_' metadata wildcard.
create table "t"."book_data"
(
  "isbn"  varchar primary key,
  "pages" integer
);

insert into "t"."book_data" values ('isbn-1', 464);

create table "t"."bookXdata"
(
  "isbn"      varchar primary key,
  "only_in_x" varchar
);

insert into "t"."bookXdata" values ('isbn-1', 'decoy');


-- Duplicate rows (R2RML 11.1): a keyless table, and a keyless parent of a join.
create table "t"."dup"
(
  "name" varchar,
  "city" varchar
);
insert into "t"."dup" values
  ('Bob', 'London'),
  ('Bob', 'London'),
  ('Ann', 'Paris');

create table "t"."dup_parent"
(
  "code"  varchar,
  "label" varchar
);
insert into "t"."dup_parent" values
  ('L', 'London'),
  ('L', 'London');

create table "t"."dup_child"
(
  "id"   integer primary key,
  "code" varchar
);
insert into "t"."dup_child" values (1, 'L');

-- Student 1 takes courses A and B, both of the CS department.
create table "t"."course"
(
  "id"   varchar primary key,
  "dept" varchar
);
insert into "t"."course" values ('A', 'CS'), ('B', 'CS');

create table "t"."enrol"
(
  "student" integer,
  "course"  varchar references "t"."course"("id"),
  primary key ("student", "course")
);
insert into "t"."enrol" values (1, 'A'), (1, 'B');

create collation t.case_insensitive (provider = icu, locale = 'und-u-ks-level2', deterministic = false);

-- Locale collation: ICU orders 'a' before 'B', code points do not.
create table "t"."collated"
(
  "id"   integer primary key,
  "name" varchar collate "und-x-icu"
);
insert into "t"."collated" values (1, 'a'), (2, 'B'), (3, 'c');

-- Natural mappings of CHAR(n), TIME, TIME WITH TIME ZONE and BYTEA (R2RML 10.2).
create table "t"."natural_more"
(
  "id"   integer primary key,
  "code" char(6),
  "at"   time,
  "atz"  time with time zone,
  "bin"  bytea,
  "f4"   real,
  "free" bpchar,
  "flag" "char"
);
insert into "t"."natural_more" values (1, 'ab', time '10:11:12.5', time with time zone '10:11:12+02',
  '\x0aff'::bytea, 90.31, 'xy', 'y');

-- Row-dependent predicates and graphs (R2RML 6.3, 9).
create table "t"."facts"
(
  "id"       integer primary key,
  "property" varchar,
  "value"    varchar,
  "graph"    varchar
);
insert into "t"."facts" values
  (1, 'color', 'red',   'g1'),
  (2, 'size',  'large', 'g2'),
  (3, 'color', 'blue',  'g2');

-- An IRI column with a value that is not an IRI (R2RML 4.3).
create table "t"."bad_iri"
(
  "id"  integer primary key,
  "uri" varchar
);
insert into "t"."bad_iri" values (1, 'http://example.com/ok'), (2, 'http://example.com/not ok');

-- Row-dependent graphs including rr:defaultGraph and NULL (R2RML 9).
create table "t"."graph_rows"
(
  "id" integer primary key,
  "g"  varchar
);
insert into "t"."graph_rows" values
  (1, 'http://example.com/graph/a'),
  (2, 'http://www.w3.org/ns/r2rml#defaultGraph'),
  (3, null);

-- TIME WITH TIME ZONE offsets that xsd:time cannot represent (R2RML 10.2).
create table "t"."time_offsets"
(
  "id" integer primary key,
  "at" time with time zone
);
insert into "t"."time_offsets" values (1, '10:11:12+01:02:03'), (2, '10:11:12+15'), (3, '10:11:12-02');

-- Rows whose row-dependent graph or predicate equals a constant one (R2RML 11.1).
create table "t"."overlaps"
(
  "id" integer primary key,
  "g"  varchar,
  "p"  varchar
);
insert into "t"."overlaps" values
  (1, 'http://example.com/graph/a', 'http://example.com/ns#p'),
  (2, 'http://example.com/graph/b', 'http://example.com/ns#q'),
  (3, 'http://www.w3.org/ns/r2rml#defaultGraph', null);

-- Join where the child has an unmapped column of the parent column's name in a locale collation.
create table "t"."name_parent"
(
  "id"   integer primary key,
  "name" varchar
);
insert into "t"."name_parent" values (1, 'p1');

create table "t"."name_child"
(
  "id"   integer primary key,
  "pid"  integer,
  "name" varchar collate "und-x-icu"
);
insert into "t"."name_child" values (1, 1, 'c1');

-- Integer columns declared serial or as an identity, and a column of a domain over integer.
create domain "t"."positive" as integer check (value > 0);

create table "t"."serial_keys"
(
  "id"    serial primary key,
  "big"   bigserial,
  "small" smallserial,
  "ident" integer generated always as identity,
  "n"     "t"."positive" unique
);
insert into "t"."serial_keys" ("n") values (5);

-- A schema at the end of the search path, for unqualified table names.
create schema "lookup";

create table "lookup"."found_late"
(
  "id"    integer primary key,
  "label" varchar
);
insert into "lookup"."found_late" values (1, 'late');

-- Dates before the common era and infinite values (R2RML 10.2).
create table "t"."far_dates"
(
  "id"   integer primary key,
  "d"    date,
  "ts"   timestamp,
  "tstz" timestamptz
);
insert into "t"."far_dates" values
  (1, date '0044-03-15 BC', timestamp '0044-03-15 10:11:12 BC', timestamptz '0001-01-01 10:11:12+00 BC'),
  (2, date 'infinity', timestamp '-infinity', timestamptz 'infinity');

-- A name longer than the 63 bytes PostgreSQL keeps of it, with a locale collation.
create table "t"."a_table_whose_name_is_longer_than_the_sixty_three_bytes_that_postgresql_keeps"
(
  "id"   integer primary key,
  "name" varchar collate "und-x-icu"
);
insert into "t"."a_table_whose_name_is_longer_than_the_sixty_three_bytes_that_postgresql_keeps"
  values (1, 'a'), (2, 'B'), (3, 'c');

do $$
begin
  execute format('alter database %I set search_path = "$user", public, lookup', current_database());
end
$$;

-- A double cannot distinguish these consecutive bigint keys.
create table t.float_child (id integer primary key, fk double precision);
create table t.bigint_parent (id bigint primary key);
insert into t.float_child values (1, 9007199254740992);
insert into t.bigint_parent values (9007199254740992), (9007199254740993);

-- Keys that are unique by their text, but not in a case-insensitive comparison: a join compares them in the collation
-- of the child column, or in that of both columns when only the unique index compares by text. The parents outnumber the
-- children, so that PostgreSQL hashes the children and does not stop at the first parent of a child.
create table t.ci_child (id integer primary key, code varchar collate t.case_insensitive);
create table t.text_parent (code varchar primary key, dept varchar);
create table t.ci_parent (code varchar collate t.case_insensitive, dept varchar);
create unique index on t.ci_parent (code collate "C");
insert into t.ci_child select i, 'a' || i from generate_series(1, 20) i;
insert into t.text_parent select c || i, 'CS' from generate_series(1, 1000) i, unnest(array['a', 'A']) c;
insert into t.ci_parent select * from t.text_parent;
analyze t.ci_child, t.text_parent, t.ci_parent;

create role no_extension login password 'test';
grant usage on schema t to no_extension;
grant select on t.serial_keys to no_extension;

-- A role that may read only some columns of a table.
create role column_reader login password 'test';
grant usage on schema t, sparql, uuid, pgcrypto to column_reader;
grant select (id, name) on t.emp to column_reader;
