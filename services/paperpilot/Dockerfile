# syntax=docker/dockerfile:1
FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
COPY services/paperpilot/pom.xml services/paperpilot/pom.xml
COPY services/paperpilot/src services/paperpilot/src
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn --batch-mode --no-transfer-progress -f services/paperpilot/pom.xml package -DskipTests

FROM eclipse-temurin:17-jre-alpine
RUN apk add --no-cache tesseract-ocr tesseract-ocr-data-eng tesseract-ocr-data-hin font-dejavu font-noto-devanagari
ADD --chmod=0644 --checksum=sha256:0ba3f2d116972e72fe9e176bc84c38e81dfb6670f4ed1f7f6c8e16a27da7cb61 https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/4.1.0/mar.traineddata /usr/share/tessdata/mar.traineddata
RUN tesseract --list-langs | grep -qx mar
WORKDIR /app
COPY --from=build /workspace/services/paperpilot/target/app.jar ./app.jar
USER 10001:10001
EXPOSE 8083
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
