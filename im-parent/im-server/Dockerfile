# 运行时镜像：复用宿主机 mvn package 产出的 jar。构建前先执行：
#   mvn -f im-parent/pom.xml -DskipTests package
FROM swr.cn-north-4.myhuaweicloud.com/ddn-k8s/docker.io/library/eclipse-temurin:17-jre-alpine

LABEL org.opencontainers.image.title="im-server"

# JVM 容器内存基线（deploy-spec DS-5）：堆上限为容器 limit 的 75%，初始堆同最大堆，OOM 自动堆转储到 /logs
ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    LOG_DIR=/logs \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:InitialRAMPercentage=75 -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/logs/heapdump.hprof -Duser.timezone=Asia/Shanghai"

WORKDIR /app

RUN addgroup -S -g 10001 app \
    && adduser -S -u 10001 -G app -h /app app \
    && mkdir -p /logs \
    && chown -R app:app /app /logs

COPY --chown=app:app target/im-server-*.jar /app/app.jar

USER 10001:10001
EXPOSE 8080 8081 18080
HEALTHCHECK --interval=10s --timeout=5s --start-period=30s --retries=12 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java -Dfile.encoding=UTF-8 -jar /app/app.jar"]
