# Railway service: a download page for the source ZIP. The Android app itself does not run on a server.
FROM alpine:3.20 AS pack
RUN apk add --no-cache zip
COPY . /src/AninetBox
RUN mkdir /public && cp /src/AninetBox/deploy/index.html /public/ && cd /src && zip -qr /public/AninetBox-source.zip AninetBox

FROM joseluisq/static-web-server:2-alpine
COPY --from=pack /public /public
CMD ["sh", "-c", "exec static-web-server --host 0.0.0.0 --port ${PORT:-8080} --root /public"]
