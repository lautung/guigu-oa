FROM maven:3.9.9-eclipse-temurin-21 AS build

# 可选镜像：受限网络下把 Maven Central 换成可达的镜像仓库，留空则保持默认。
ARG MAVEN_MIRROR_URL=""

WORKDIR /build
# 依赖层（#313）：先只拷 POM 再解析依赖，业务源码变更只让后面的 COPY 失效，
# 依赖层仍命中缓存。新增模块时同步补一行 COPY。
COPY pom.xml ./
COPY lingshu-oa-common/pom.xml lingshu-oa-common/pom.xml
COPY lingshu-oa-framework/pom.xml lingshu-oa-framework/pom.xml
COPY lingshu-oa-security/pom.xml lingshu-oa-security/pom.xml
COPY lingshu-oa-model/pom.xml lingshu-oa-model/pom.xml
COPY lingshu-oa-storage/pom.xml lingshu-oa-storage/pom.xml
COPY lingshu-oa-audit/pom.xml lingshu-oa-audit/pom.xml
COPY lingshu-oa-auth/pom.xml lingshu-oa-auth/pom.xml
COPY lingshu-oa-notice/pom.xml lingshu-oa-notice/pom.xml
COPY lingshu-oa-process/pom.xml lingshu-oa-process/pom.xml
COPY lingshu-oa-monitor/pom.xml lingshu-oa-monitor/pom.xml
COPY lingshu-oa-dict/pom.xml lingshu-oa-dict/pom.xml
COPY lingshu-oa-config/pom.xml lingshu-oa-config/pom.xml
COPY lingshu-oa-attendance/pom.xml lingshu-oa-attendance/pom.xml
COPY lingshu-oa-server/pom.xml lingshu-oa-server/pom.xml
COPY lingshu-oa-coverage-report/pom.xml lingshu-oa-coverage-report/pom.xml
# 只缓存 repository：settings.xml 若一起缓存，未传镜像源的构建会沿用上一次的镜像配置。
RUN --mount=type=cache,target=/root/.m2/repository set -eu; \
    if [ -n "$MAVEN_MIRROR_URL" ]; then \
      mkdir -p /root/.m2; \
      printf '<settings><mirrors><mirror><id>build-mirror</id><mirrorOf>*</mirrorOf><url>%s</url></mirror></mirrors></settings>\n' "$MAVEN_MIRROR_URL" > /root/.m2/settings.xml; \
    fi; \
    mvn -B -ntp -DskipTests -pl lingshu-oa-server -am dependency:go-offline

# 应用层：源码变更只影响这一层。
COPY . .
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn -B -ntp -DskipTests -pl lingshu-oa-server -am package

FROM eclipse-temurin:21-jre

WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --home-dir /app app \
    && mkdir -p /var/lib/lingshu-oa/process-definitions \
    && chown -R app:app /var/lib/lingshu-oa
COPY --from=build --chown=app:app /build/lingshu-oa-server/target/lingshu-oa-server.jar /app/lingshu-oa-server.jar

USER app
EXPOSE 8800
# 演示栈（dev,demo）启用 readiness 探针；生产关闭 probes，只暴露 /actuator/health，
# compose.prod.yaml 会用 /actuator/health 覆盖这条健康检查。
HEALTHCHECK --interval=10s --timeout=3s --start-period=45s --retries=18 \
    CMD curl --fail --silent http://127.0.0.1:8800/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-jar", "/app/lingshu-oa-server.jar"]
