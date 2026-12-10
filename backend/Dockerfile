# 빌드 단계
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B package -DskipTests

# 실행 단계
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 1001 app
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar

# 기동 시간 단축 (Render 무료 인스턴스는 CPU가 작아 기동에 약 3분이 걸린다)
# 1) jar를 풀어 두고 2) 연습 기동으로 클래스 데이터 공유(CDS) 아카이브를 만든다.
#    연습 기동은 컨텍스트만 띄우고 바로 끝나며(spring.context.exit=onRefresh), DB에는 접속하지 않는다.
RUN java -Djarmode=tools -jar app.jar extract --destination extracted \
 && cd extracted \
 && java -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -XX:ArchiveClassesAtExit=app.jsa \
      -Dspring.context.exit=onRefresh \
      -Dspring.profiles.active=cds \
      -jar app.jar \
 && chown -R app /app/extracted

WORKDIR /app/extracted
USER app
EXPOSE 8090
# TieredStopAtLevel=1: 최적화 컴파일(C2)을 쓰지 않아 CPU가 작을 때 기동이 빠르다
# UseSerialGC: 메모리 512MB·CPU 1개 미만 환경에 맞는 가벼운 GC
ENTRYPOINT ["java", "-XX:SharedArchiveFile=app.jsa", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "-jar", "app.jar"]
