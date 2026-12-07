# Tino: back-end e painel num servico so.
#
# Etapa 1 compila o .jar com o Maven wrapper do projeto; etapa 2 roda o .jar
# numa imagem so com o Java, levando junto a pasta painel/, que o back-end
# serve como paginas estaticas (spring.web.resources.static-locations).

FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B package -DskipTests && cp target/*.jar app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/app.jar app.jar
COPY painel painel

# Plano gratuito do Render: 512 MB de memoria.
ENV JAVA_OPTS="-Xmx320m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
EXPOSE 8080
# O Render informa a porta em PORT; localmente fica 8080.
CMD ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar app.jar"]
