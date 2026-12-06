FROM eclipse-temurin:21-jdk-alpine AS maven
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/

FROM maven AS build
RUN sh mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/target/petpass-api-*.jar /app/petpass-api.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/petpass-api.jar"]
