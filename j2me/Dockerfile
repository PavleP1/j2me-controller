FROM ubuntu:22.04

ENV DEBIAN_FRONTEND=noninteractive
RUN dpkg --add-architecture i386 && apt-get update && apt-get install -y \
    libc6:i386 libxext6:i386 libxrender1:i386 libxtst6:i386 libxi6:i386 \
    libxt6:i386 libstdc++6:i386 libx11-6:i386 libice6:i386 libsm6:i386 \
    libnsl-dev:i386 libbsd0:i386 wget unzip tar make python3 ca-certificates \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /opt/j2me
RUN wget -q "https://repo.huaweicloud.com/java/jdk/8u202-b08/jdk-8u202-linux-i586.tar.gz" \
    && tar -xzf jdk-8u202-linux-i586.tar.gz \
    && rm jdk-8u202-linux-i586.tar.gz

# Download Oracle's self-extracting WTK archive and locate the actual ZIP
# start by validating candidate offsets; the installer header changes.
RUN wget -q --no-cookies --no-check-certificate \
      --header "Cookie: oraclelicense=accept-securebackup-cookie" \
      "https://download.oracle.com/otn-pub/java/sun_java_wireless_toolkit/2.5.2_01/sun_java_wireless_toolkit-2.5.2_01-linuxi486.bin.sh" \
    && python3 - <<'PY'
from pathlib import Path
from zipfile import ZipFile
from io import BytesIO
data = Path("sun_java_wireless_toolkit-2.5.2_01-linuxi486.bin.sh").read_bytes()
needle = b"PK\\x03\\x04"
pos = 0
while True:
    pos = data.find(needle, pos)
    if pos < 0:
        raise SystemExit("No valid ZIP payload found in Oracle WTK installer")
    candidate = BytesIO(data[pos:])
    try:
        with ZipFile(candidate) as archive:
            archive.infolist()
        Path("wtk.zip").write_bytes(data[pos:])
        print("Found valid WTK ZIP payload at byte", pos)
        break
    except Exception:
        pos += 1
PY
RUN mkdir -p /opt/j2me/wtk && unzip -q wtk.zip -d /opt/j2me/wtk/ \
    && rm sun_java_wireless_toolkit-2.5.2_01-linuxi486.bin.sh wtk.zip

ENV JAVA_HOME=/opt/j2me/jdk1.8.0_202
ENV WTK_HOME=/opt/j2me/wtk
ENV PATH="${JAVA_HOME}/bin:${WTK_HOME}/bin:${PATH}"
WORKDIR /workspace
RUN java -version && test -d "${WTK_HOME}"
CMD ["/bin/bash"]
