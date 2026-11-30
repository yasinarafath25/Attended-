# Runs the pre-built server (made by package.ps1: server/ = gradle :server:installDist output).
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY server/ /app/
RUN chmod +x /app/bin/server
EXPOSE 8080
CMD ["/app/bin/server"]
