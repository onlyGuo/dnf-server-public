# Frontend Build Stage
FROM --platform=$BUILDPLATFORM node:22-alpine AS frontend
WORKDIR /app/webui
COPY webui2/package*.json ./
RUN npm install --registry=https://registry.npmmirror.com
COPY webui2 ./
# Skip TypeScript check (vue-tsc), just build with vite
RUN npx vite build

# Backend Build Stage
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app
COPY pom.xml .
COPY src ./src
COPY --from=frontend /app/webui/dist/ ./src/main/resources/static/
# Package the application (skip tests for speed)
RUN --mount=type=cache,id=dnf-web-m2,target=/root/.m2/repository mvn -B -ntp clean package -DskipTests

# Runtime Stage
FROM eclipse-temurin:21-jre

# Install Nginx & gettext & openssl & tzdata & mysql-client
# use eclipse-temurin (Ubuntu/Debian based) which supports apt-get
RUN apt-get update && \
    apt-get install -y nginx gettext-base openssl tzdata mariadb-client python3 && \
    ln -sf /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone && \
    apt-get clean && \
    rm -rf /var/lib/apt/lists/*

# Set Timezone & UTF-8 Locale ENV
ENV TZ=Asia/Shanghai LANG=C.UTF-8 LC_ALL=C.UTF-8

WORKDIR /app

# Copy Frontend Artifacts to Nginx specific dir
COPY --from=frontend /app/webui/dist /app/static

# Copy Backend Artifact
COPY --from=backend /app/target/*.jar app.jar

# Copy Nginx Config & Entrypoint & Init SQL
COPY nginx.conf.template /etc/nginx/nginx.conf.template
COPY entrypoint.sh /app/entrypoint.sh
COPY init.sql /app/init.sql.template
COPY deploy/integrated/init_db.py /app/init_db.py
COPY deploy/integrated/ /app/dnf-integration/
RUN chmod +x /app/entrypoint.sh

# Environment Variables
ENV NGINX_PORT=80
ENV SERVER_PORT=9001
# Database Config
ENV SPRING_DATASOURCE_URL=""
ENV SPRING_DATASOURCE_USERNAME=""
ENV SPRING_DATASOURCE_PASSWORD=""
ENV SPRING_DATASOURCE_DRIVER_CLASS_NAME="com.mysql.jdbc.Driver"

# Volume for data with keys
VOLUME /app/data

# Expose Nginx Port
EXPOSE 80

# Start
ENTRYPOINT ["/app/entrypoint.sh"]
