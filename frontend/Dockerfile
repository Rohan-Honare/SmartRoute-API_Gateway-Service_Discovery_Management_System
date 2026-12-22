# syntax=docker/dockerfile:1
FROM node:22-alpine AS build
WORKDIR /app
ARG VITE_API_BASE_URL=http://localhost:8080
ARG VITE_EUREKA_DASHBOARD_URL=http://localhost:8761
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL
ENV VITE_EUREKA_DASHBOARD_URL=$VITE_EUREKA_DASHBOARD_URL
COPY package.json package-lock.json* ./
RUN npm ci || npm install
COPY . .
RUN npm run build

FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
