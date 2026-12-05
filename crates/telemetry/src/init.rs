use thiserror::Error;
use tracing_subscriber::filter::LevelFilter;
use tracing_subscriber::fmt;
use tracing_subscriber::prelude::*;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum LogLevel {
    Trace,
    Debug,
    Info,
    Warn,
    Error,
    Off,
}

impl LogLevel {
    pub fn as_filter(self) -> LevelFilter {
        match self {
            LogLevel::Trace => LevelFilter::TRACE,
            LogLevel::Debug => LevelFilter::DEBUG,
            LogLevel::Info => LevelFilter::INFO,
            LogLevel::Warn => LevelFilter::WARN,
            LogLevel::Error => LevelFilter::ERROR,
            LogLevel::Off => LevelFilter::OFF,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum LogFormat {
    Text,
    Json,
}

#[derive(Debug, Clone)]
pub struct TelemetryOptions {
    /// 服务名，同时作为 Android logcat tag。
    pub service_name: String,
    pub level: LogLevel,
    pub format: LogFormat,
    /// None 时：Android 关闭颜色，其它平台自动检测。
    pub ansi: Option<bool>,
}

impl Default for TelemetryOptions {
    fn default() -> Self {
        Self {
            service_name: "jasmine-agent".to_string(),
            level: LogLevel::Info,
            format: LogFormat::Text,
            ansi: None,
        }
    }
}

#[derive(Debug, Clone, Error)]
pub enum InitError {
    #[error("log backend init failed: {0}")]
    Backend(String),
    #[error("tracing subscriber init failed: {0}")]
    Subscriber(String),
}

/// 初始化全局遥测。重复调用是安全的（保留首次配置并返回 Ok）。
pub fn init(options: &TelemetryOptions) -> Result<(), InitError> {
    init_platform_logging(options)?;

    if has_global_subscriber() {
        return Ok(());
    }

    let filter = options.level.as_filter();
    let ansi = options.ansi.unwrap_or(!cfg!(target_os = "android"));

    #[cfg(target_os = "android")]
    let writer = || AndroidLogWriter::default();
    #[cfg(not(target_os = "android"))]
    let writer = std::io::stderr;

    let result = match options.format {
        LogFormat::Json => tracing_subscriber::registry()
            .with(filter)
            .with(
                fmt::layer()
                    .json()
                    .flatten_event(true)
                    .with_current_span(true)
                    .with_span_list(false)
                    .with_ansi(false)
                    .with_writer(writer),
            )
            .try_init(),
        LogFormat::Text => tracing_subscriber::registry()
            .with(filter)
            .with(
                fmt::layer()
                    .with_target(false)
                    .with_thread_names(false)
                    .with_ansi(ansi)
                    .with_writer(writer),
            )
            .try_init(),
    };

    result.map_err(|err| InitError::Subscriber(err.to_string()))
}

fn has_global_subscriber() -> bool {
    tracing::dispatcher::has_been_set()
}

#[cfg(target_os = "android")]
fn init_platform_logging(options: &TelemetryOptions) -> Result<(), InitError> {
    // android_logger 的 tag 需要 'static str，进程生命周期内只泄漏一次。
    let tag: &'static str = Box::leak(options.service_name.clone().into_boxed_str());
    android_logger::init_once(
        android_logger::Config::default()
            .with_max_level(log::LevelFilter::Info)
            .with_tag(tag)
            .format(|buffer, record| writeln!(buffer, "{}", record.args())),
    );

    // panic 信息在 Android 上默认看不到，接管一次以便落进 logcat。
    let default_hook = std::panic::take_hook();
    std::panic::set_hook(Box::new(move |info| {
        log::error!("rust panic: {info}");
        default_hook(info);
    }));

    Ok(())
}

#[cfg(not(target_os = "android"))]
fn init_platform_logging(_options: &TelemetryOptions) -> Result<(), InitError> {
    Ok(())
}

#[cfg(target_os = "android")]
#[derive(Default)]
struct AndroidLogWriter {
    buffer: Vec<u8>,
}

#[cfg(target_os = "android")]
impl std::io::Write for AndroidLogWriter {
    fn write(&mut self, buf: &[u8]) -> std::io::Result<usize> {
        self.buffer.extend_from_slice(buf);
        Ok(buf.len())
    }

    fn flush(&mut self) -> std::io::Result<()> {
        if self.buffer.is_empty() {
            return Ok(());
        }
        let text = String::from_utf8_lossy(&self.buffer);
        for line in text.lines().filter(|line| !line.trim().is_empty()) {
            log::info!("{line}");
        }
        self.buffer.clear();
        Ok(())
    }
}

#[cfg(target_os = "android")]
impl Drop for AndroidLogWriter {
    fn drop(&mut self) {
        let _ = std::io::Write::flush(self);
    }
}
