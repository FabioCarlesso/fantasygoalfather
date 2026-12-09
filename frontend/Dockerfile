# syntax=docker/dockerfile:1
# Build estático do Vite servido por nginx (SPA + PWA).
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# Opcional: URL da API embutida no build. Vazia (padrão) = mesma origem, via proxy do nginx.
ARG VITE_API_URL=
ENV VITE_API_URL=$VITE_API_URL
RUN npm run build

FROM nginx:1.27-alpine
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html
# O Railway injeta PORT; localmente o container escuta na 80.
ENV PORT=80
# Backend para onde o nginx faz proxy de /api, /actuator, /oauth2, /login/oauth2 e /logout.
# No Railway: a URL privada do serviço backend (ex.: http://backend.railway.internal:8080).
ENV BACKEND_URL=http://backend:8080
# Faz o entrypoint do nginx exportar NGINX_LOCAL_RESOLVERS (DNS do /etc/resolv.conf) para o template.
ENV NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1
EXPOSE 80
