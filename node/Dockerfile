FROM node:22-slim AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY app.js server.js index.html ./
COPY test ./test
RUN npm test && npm run build

FROM node:22-slim
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --omit=dev
COPY --from=build /app/app.js /app/server.js /app/index.html ./
ENV APP_HOST=0.0.0.0
USER 1000:1000
EXPOSE 8083
ENTRYPOINT ["node", "app.js"]
