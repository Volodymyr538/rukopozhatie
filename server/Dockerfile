FROM node:24-slim

WORKDIR /app
ENV NODE_ENV=production

COPY package.json package-lock.json* ./
RUN npm install --omit=dev || npm install

COPY . .

ENV PORT=8080
ENV DATA_DIR=/data
ENV UPLOAD_DIR=/data/uploads
VOLUME ["/data"]
EXPOSE 8080

CMD ["node", "src/index.js"]
