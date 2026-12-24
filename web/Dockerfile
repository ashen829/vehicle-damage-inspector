# Build one app: docker build --build-arg APP=capture web
FROM node:26.15.1-alpine@sha256:5f34ae846dc28d3666d2929d94301a3cf79ca946c36f467525ee869dfb171e33 AS build
WORKDIR /build
ENV NG_CLI_ANALYTICS=false
COPY package.json package-lock.json .npmrc ./
RUN npm ci
COPY angular.json tsconfig.json ./
COPY apps apps
COPY libs libs
ARG APP
RUN npx ng build "$APP"

FROM nginxinc/nginx-unprivileged:1.31.7-alpine-slim@sha256:a8cb0f33d51fa107c96fd2bd3a71aaf564ec131e9d2bdf8700944f0ed8b170d7
# The base image can be older than the newest security fixes.
USER root
RUN apk upgrade --no-cache
USER 101
ARG APP
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /build/dist/$APP/browser /usr/share/nginx/html
EXPOSE 8080
