//! Joins Vosk's per-utterance JSON results into one text.
#![cfg_attr(not(target_os = "android"), allow(dead_code))]

/// Reads a string value from Vosk's flat JSON, e.g. `{"text" : "hello"}`.
/// The English model emits no characters that need escaping.
pub fn field<'a>(json: &'a str, key: &str) -> &'a str {
    let quoted = format!("\"{key}\"");
    json.find(&quoted)
        .map(|i| &json[i + quoted.len()..])
        .and_then(|rest| rest.split('"').nth(1))
        .unwrap_or("")
}

pub fn join(head: &str, tail: &str) -> String {
    match (head.is_empty(), tail.is_empty()) {
        (true, _) => tail.to_string(),
        (_, true) => head.to_string(),
        _ => format!("{head} {tail}"),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_fields() {
        assert_eq!(field("{\n  \"text\" : \"it's me\"\n}", "text"), "it's me");
        assert_eq!(field("{\"partial\" : \"\"}", "partial"), "");
        assert_eq!(field("{}", "text"), "");
    }

    #[test]
    fn joins_without_stray_spaces() {
        assert_eq!(join("", "a"), "a");
        assert_eq!(join("a", ""), "a");
        assert_eq!(join("a", "b"), "a b");
    }
}
