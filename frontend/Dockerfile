# Builds one Angular application (web = MedLeakCheck, dashboard = MedLeakCheck Console) and serves it with nginx.
#   docker build --build-arg PROJECT=web ./frontend
FROM node:22.23.2-slim AS build
WORKDIR /work
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
ARG PROJECT=web
RUN npx ng build ${PROJECT} --configuration production

FROM nginx:1.27-alpine
ARG PROJECT=web
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /work/dist/${PROJECT}/browser /usr/share/nginx/html
EXPOSE 80
