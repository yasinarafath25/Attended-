# Build from the repository root:
#   ./gradlew :server:installDist
#   docker build -f server/Dockerfile -t attendants-server .
#   docker run -p 8080:8080 -v attendants-data:/data attendants-server
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY server/build/install/server/ /app/
ENV PORT=8080 DATA_FILE=/data/attendants-state.json
VOLUME /data
EXPOSE 8080
CMD ["/app/bin/server"]
