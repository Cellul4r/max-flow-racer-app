# syntax=docker/dockerfile:1
# The site's image: nginx with the built pages. Build it from the repository root, with deploy/docker-compose.yml
# (docs/deploy.md), because the type check reads a file of the backend's tests.

FROM node:24-alpine AS build
WORKDIR /project/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY backend/src/test/resources/gameplay/rule-examples.json /project/backend/src/test/resources/gameplay/
COPY frontend/ ./
# The address on /privacy and /terms. It becomes part of the pages, so it is needed here and not when nginx starts.
ARG VITE_CONTACT_EMAIL
RUN npm run build
# Compressed once here instead of for every visitor, because the server's CPU is small.
RUN find dist -type f -size +1k \( -name '*.js' -o -name '*.css' -o -name '*.svg' -o -name '*.html' \) -exec gzip -9 -k {} +

# Not the "slim" one, which lacks nginx's module for Let's Encrypt.
FROM nginx:1.30.9-alpine
RUN rm -r /etc/nginx/conf.d/* /usr/share/nginx/html/*
COPY deploy/nginx/nginx.conf deploy/nginx/certificates.conf /etc/nginx/
COPY deploy/nginx/site.conf.template /etc/nginx/templates/
COPY --chmod=755 deploy/nginx/16-site-name.envsh /docker-entrypoint.d/
COPY --from=build /project/frontend/dist /usr/share/nginx/html
