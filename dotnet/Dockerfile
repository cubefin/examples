FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
WORKDIR /source
COPY src/Example.csproj src/
COPY tests/Example.Tests.csproj tests/
RUN dotnet restore tests/Example.Tests.csproj
COPY src/ src/
COPY tests/ tests/
RUN dotnet test tests/Example.Tests.csproj -c Release --no-restore
RUN dotnet publish src/Example.csproj -c Release --no-restore -o /output

FROM mcr.microsoft.com/dotnet/aspnet:10.0
WORKDIR /app
COPY --from=build /output/ ./
ENV ASPNETCORE_URLS=http://0.0.0.0:8085
USER 1000:1000
EXPOSE 8085
ENTRYPOINT ["dotnet", "Example.dll"]
