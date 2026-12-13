FROM docker.io/library/postgres:16-alpine

WORKDIR /tmp

RUN apk add git build-base autoconf automake libtool pkgconf pcre2-dev
# pgsparql is pinned to the next-branch commit the sparql-engine next branch is tested with.
RUN git clone -b next https://github.com/idsm-src/pgsparql.git && git -C pgsparql checkout 743e2250cc1dbf1612d8cc3811c4bd8e3b13cbe2
RUN cd pgsparql && autoreconf -i && CFLAGS="-O2 -Wall" ./configure && make install

COPY initdb.sql /docker-entrypoint-initdb.d/initdb.sql
