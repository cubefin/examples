FROM rust:1-bookworm AS build
WORKDIR /source
COPY Cargo.toml Cargo.lock ./
COPY src/ src/
COPY index.html ./
RUN cargo test --locked && cargo build --locked --release

FROM debian:bookworm-slim
COPY --from=build /source/target/release/cubefin-example-rust /usr/local/bin/example
ENV APP_ADDR=0.0.0.0:8087
USER 1000:1000
EXPOSE 8087
ENTRYPOINT ["example"]
