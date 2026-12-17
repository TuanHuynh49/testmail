# ============================================================
# Stage 1: Build file WAR bằng Maven + JDK 17
# ============================================================
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

# Copy pom.xml trước để tận dụng Docker layer cache
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy mã nguồn và đóng gói WAR
COPY src ./src
RUN mvn clean package -DskipTests -B

# ============================================================
# Stage 2: Chạy ứng dụng trên Apache Tomcat 10.1 (Jakarta EE)
# ============================================================
FROM tomcat:10.1-jdk17-temurin

# Xóa các app mặc định của Tomcat
RUN rm -rf /usr/local/tomcat/webapps/*

# Deploy WAR thành ROOT.war để truy cập trực tiếp tại domain gốc (/)
COPY --from=build /app/target/*.war /usr/local/tomcat/webapps/ROOT.war

# Render tự động nhận cổng 8080 khi expose
EXPOSE 8080

CMD ["catalina.sh", "run"]
