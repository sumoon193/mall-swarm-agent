FROM node:22.12-alpine AS build
WORKDIR /app
ENV NODE_OPTIONS=--max-old-space-size=1024
COPY frontends/mall-admin-web/package.json frontends/mall-admin-web/package-lock.json ./
RUN npm ci
COPY frontends/mall-admin-web/ ./
ARG VITE_BASE_SERVER_URL=http://127.0.0.1:18201/mall-admin
ARG VITE_MINIO_UPLOAD_URL=/minio/upload
ENV VITE_BASE_SERVER_URL=${VITE_BASE_SERVER_URL} \
    VITE_MINIO_UPLOAD_URL=${VITE_MINIO_UPLOAD_URL} \
    VITE_USE_OSS=false
RUN npm run build-only

FROM nginx:1.27-alpine
COPY deploy/frontends/mall-admin-web/nginx.conf /etc/nginx/nginx.conf
COPY --from=build /app/dist /usr/share/nginx/html
USER 101
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --retries=10 CMD wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1
