FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
COPY banking-app/pom.xml banking-app/pom.xml
COPY automation-framework/pom.xml automation-framework/pom.xml
COPY banking-app/src banking-app/src
RUN mvn -B -ntp -pl banking-app -am -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN groupadd --system smartbank && useradd --system --gid smartbank smartbank
COPY --from=build /workspace/banking-app/target/banking-app-1.0.0.jar /app/app.jar
USER smartbank
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
