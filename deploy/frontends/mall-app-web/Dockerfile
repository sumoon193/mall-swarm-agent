FROM node:22.12-alpine AS build
WORKDIR /app
ENV NODE_OPTIONS=--max-old-space-size=1024
COPY frontends/mall-app-web/package.json frontends/mall-app-web/package-lock.json ./
RUN npm ci
COPY frontends/mall-app-web/ ./
ARG VITE_API_BASE_URL=http://127.0.0.1:18201/mall-portal
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL} \
    VITE_USE_ALIPAY=false
RUN npm run build:h5

FROM nginx:1.27-alpine
COPY deploy/frontends/mall-app-web/nginx.conf /etc/nginx/nginx.conf
COPY --from=build /app/dist/build/h5 /usr/share/nginx/html
USER 101
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --retries=10 CMD wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1
