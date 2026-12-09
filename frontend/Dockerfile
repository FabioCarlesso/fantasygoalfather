# syntax=docker/dockerfile:1
# Build estático do Vite servido por nginx (SPA + PWA).
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# URL da API embutida no build (o navegador chama este endereço).
ARG VITE_API_URL=http://localhost:8080
ENV VITE_API_URL=$VITE_API_URL
RUN npm run build

FROM nginx:1.27-alpine
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html
# O Railway injeta PORT; localmente o container escuta na 80.
ENV PORT=80
EXPOSE 80
