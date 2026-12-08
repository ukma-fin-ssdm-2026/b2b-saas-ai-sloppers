# syntax=docker/dockerfile:1

FROM --platform=$BUILDPLATFORM node:22-alpine AS build
WORKDIR /app

COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund

COPY . .
# lint and audit run in CI, the image only builds the static bundle
RUN npm run build

# non-root nginx, listens on 8080
FROM nginxinc/nginx-unprivileged:1.28-alpine

# at start the entrypoint renders templates/*.template into conf.d/, filling ${...} from the environment;
# NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1 puts the nameservers of /etc/resolv.conf into NGINX_LOCAL_RESOLVERS
COPY docker/default.conf.template /etc/nginx/templates/default.conf.template
ENV NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1
# compose service name; Kubernetes sets the full Service name (infra/kube/Services/Frontend/deployment.yaml)
ENV BACKEND_UPSTREAM_HOST=backend
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 8080
