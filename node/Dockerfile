FROM node:22-slim
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --omit=dev
COPY app.js ./
ENV APP_HOST=0.0.0.0
USER 1000:1000
EXPOSE 8083
ENTRYPOINT ["node", "app.js"]
