require 'json'

module Example
  def self.handle(method, path)
    return [404, { message: 'not found' }] unless method == 'GET' && %w[/ /hello /fail].include?(path)

    status = path == '/fail' ? 500 : 200
    [status, { language: 'Ruby', route: path, status: status,
               message: status == 200 ? 'Ruby example is running' : 'intentional error' }]
  end
end

if $PROGRAM_NAME == __FILE__
  require 'webrick'
  require 'opentelemetry/sdk'
  require 'opentelemetry-exporter-otlp'

  OpenTelemetry::SDK.configure do |config|
    config.service_name = ENV.fetch('OTEL_SERVICE_NAME', 'observer-example-ruby')
  end
  tracer = OpenTelemetry.tracer_provider.tracer('cubefin.example.ruby')

  server = WEBrick::HTTPServer.new(BindAddress: ENV.fetch('APP_HOST', '127.0.0.1'),
                                   Port: Integer(ENV.fetch('APP_PORT', '8084')))
  require 'socket'
  page = File.read(File.join(__dir__, 'index.html'))
  host = Socket.gethostname

  # / returns the example page. /hello and /fail return JSON with the trace ID.
  server.mount_proc('/') do |request, response|
    method = request.request_method
    path = request.path
    status, body = Example.handle(method, path)
    parent = OpenTelemetry.propagation.extract(request.header.transform_values(&:first))
    route = path if status != 404
    OpenTelemetry::Context.with_current(parent) do
      tracer.in_span(route ? "#{method} #{route}" : method, kind: :server) do |span|
        span.set_attribute('http.request.method', method)
        span.set_attribute('http.route', route) if route
        span.set_attribute('http.response.status_code', status)
        span.status = OpenTelemetry::Trace::Status.error if status >= 500
        ids = { trace_id: span.context.hex_trace_id, span_id: span.context.hex_span_id }
        response.status = status
        if path == '/' && status == 200
          response['Content-Type'] = 'text/html; charset=utf-8'
          response.body = page
        else
          response['Content-Type'] = 'application/json'
          response.body = JSON.generate(status == 404 ? body : body.merge(host: host, **ids))
        end
        puts JSON.generate(message: 'request handled', route: route, status: status, **ids)
        $stdout.flush
      end
    end
  end
  %w[INT TERM].each { |signal| trap(signal) { server.shutdown } }
  server.start
  OpenTelemetry.tracer_provider.shutdown
end
