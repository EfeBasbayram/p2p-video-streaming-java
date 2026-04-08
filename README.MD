\# P2P Video Streaming Application



A Java-based peer-to-peer video streaming application that enables peers to discover each other, search shared video catalogs, download video chunks in parallel, and stream media through a graphical user interface.



\## Features

\- Peer discovery over UDP

\- File chunk transfer over TCP

\- Parallel chunk-based video downloading

\- Local video catalog scanning and search

\- Graphical user interface for peer interaction

\- VLCJ-based media playback

\- Headless peer mode for distributed testing

\- Docker-based multi-peer test environment



\## Technologies

\- Java

\- Java Swing

\- TCP / UDP socket programming

\- VLCJ

\- Docker / Docker Compose



\## Project Structure

\- `src/` – Main source files

\- `lib/` – External libraries

\- `Dockerfile` – Container build file

\- `docker-compose.yml` – Multi-peer Docker test setup

\- `TEST\_DOCKER.bat` – Quick test script for Docker environment



\## Main Components

\- `DiscoveryService` – Handles peer discovery and message forwarding

\- `CatalogService` – Scans and searches locally shared video files

\- `ChunkServer` – Serves file chunks over TCP

\- `ChunkClient` – Requests file chunks from peers

\- `DownloadFileParallelWithCallback` – Downloads video chunks in parallel

\- `GuiApp` – Main desktop interface

\- `VlcPlayerPanel` – Embedded media player integration

\- `HeadlessMain` – Runs a non-GUI peer for testing



\## How to Run



\### Run locally

1\. Make sure Java 17 or a compatible JDK is installed

2\. Make sure VLC is installed if VLCJ playback is required

3\. Compile the source files

4\. Run `Main.java` for the GUI version or `HeadlessMain` for a headless peer



\### Run with Docker

1\. Install Docker and Docker Compose

2\. Run the provided Docker test setup

3\. Start multiple peers using `docker-compose.yml`



\## What I Learned

\- Peer-to-peer system design

\- TCP and UDP socket programming

\- Distributed file transfer with chunking

\- Parallel download logic

\- Java GUI development

\- Docker-based distributed testing



\## Author

Efe Basbayram

