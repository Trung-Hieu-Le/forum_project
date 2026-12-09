# syntax=docker/dockerfile:1
# Public entry point: reverse proxy to the SPA and the API. Non-root, listens on 8080 inside the container.
FROM nginxinc/nginx-unprivileged:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
