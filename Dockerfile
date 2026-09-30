FROM eclipse-temurin:25-jre

LABEL authors="lequa"

WORKDIR /app

ARG JAR_FILE=target/*.jar

COPY ${JAR_FILE} app.jar

ENV TZ=Asia/Ho_Chi_Minh

EXPOSE 8080

ENTRYPOINT ["java", "-Duser.timezone=Asia/Ho_Chi_Minh", "-jar", "app.jar"]