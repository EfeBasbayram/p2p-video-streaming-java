FROM eclipse-temurin:17-jdk

WORKDIR /app

# Java kaynakları ve kütüphaneleri kopyala
COPY src /app/src
COPY lib /app/lib

# Derle (tüm .java dosyalarını out/ klasörüne)
# Find all .java files and compile them
RUN mkdir -p /app/out && \
    find /app/src -name "*.java" -type f | xargs javac -cp "/app/lib/*" -d /app/out

# Varsayılan shared video klasörü
RUN mkdir -p /videos

# Varsayılan komut: HeadlessMain (UDP 50000, TCP 50010, root /videos)
CMD ["java", "-cp", "/app/out:/app/lib/*", "HeadlessMain", "50000", "50010", "/videos"]
