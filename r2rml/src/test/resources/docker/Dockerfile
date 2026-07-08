FROM docker.io/library/postgres:16-alpine

WORKDIR /tmp

RUN apk add git build-base autoconf automake libtool pkgconf pcre2-dev
RUN git clone https://github.com/idsm-src/pgsparql.git
RUN cd pgsparql && autoreconf -i && CFLAGS="-O2 -Wall" ./configure && make install

COPY initdb.sql /docker-entrypoint-initdb.d/initdb.sql
