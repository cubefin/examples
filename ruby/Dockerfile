FROM ruby:3.4 AS build
WORKDIR /app
COPY Gemfile ./
RUN bundle install
COPY app.rb app_test.rb index.html ./
RUN bundle exec ruby app_test.rb

FROM ruby:3.4-slim
WORKDIR /app
COPY --from=build /usr/local/bundle /usr/local/bundle
COPY --from=build /app/Gemfile.lock /app/Gemfile.lock
COPY app.rb Gemfile index.html ./
ENV APP_HOST=0.0.0.0
USER 1000:1000
EXPOSE 8084
ENTRYPOINT ["bundle", "exec", "ruby", "app.rb"]
