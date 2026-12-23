//! Fixed-phrase command parser. A command must be the whole utterance.
//! Output is "verb" or "verb\targument"; empty means "not a command".

const NUMBERS: [&str; 20] = [
    "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
    "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen",
    "nineteen",
];
const TENS: [&str; 4] = ["twenty", "thirty", "forty", "fifty"];

/// Reads one number (0..=59) from the front.
fn number<'a>(w: &'a [&'a str]) -> Option<(u32, &'a [&'a str])> {
    let (first, rest) = w.split_first()?;
    if let Some(t) = TENS.iter().position(|x| x == first) {
        let tens = 20 + 10 * t as u32;
        let unit = rest.first().and_then(|u| NUMBERS[1..10].iter().position(|x| x == u));
        return Some(match unit {
            Some(u) => (tens + u as u32 + 1, &rest[1..]),
            None => (tens, rest),
        });
    }
    let n = NUMBERS.iter().position(|x| x == first)?;
    Some((n as u32, rest))
}

/// "seven thirty p m" -> "19:30"
fn time(words: &[&str]) -> Option<String> {
    let mut text = format!(" {} ", words.join(" "));
    let pm = [" p m ", " pm ", " in the evening ", " in the afternoon ", " at night "];
    let am = [" a m ", " am ", " in the morning "];
    let mut half = None;
    for (marks, is_pm) in [(&pm[..], true), (&am[..], false)] {
        for mark in marks {
            if text.ends_with(mark) {
                text.truncate(text.len() - mark.len() + 1);
                half = Some(is_pm);
            }
        }
    }
    let text = text.replace(" o'clock ", " ").replace(" o clock ", " ");
    let w: Vec<&str> = text.split_whitespace().collect();
    let (mut hour, mut rest) = number(&w)?;
    if rest.first() == Some(&"oh") {
        rest = &rest[1..];
    }
    let mut minute = 0;
    if !rest.is_empty() {
        let (m, tail) = number(rest)?;
        if !tail.is_empty() {
            return None;
        }
        minute = m;
    }
    if let Some(pm) = half {
        if !(1..=12).contains(&hour) {
            return None;
        }
        hour = hour % 12 + if pm { 12 } else { 0 };
    }
    (hour < 24).then(|| format!("{hour:02}:{minute:02}"))
}

pub fn parse(said: &str) -> String {
    let w: Vec<&str> = said.split_whitespace().filter(|w| *w != "please").collect();
    let phrase = w.join(" ");
    let fixed = match phrase.as_str() {
        "back" | "go back" => "back",
        "home" | "go home" => "home",
        "recent apps" | "show recent apps" | "open recent apps" => "recents",
        "notifications" | "show notifications" | "open notifications" => "notifications",
        "scroll up" => "scroll\tup",
        "scroll down" => "scroll\tdown",
        "volume up" | "increase volume" | "increase the volume" => "volume\tup",
        "volume down" | "decrease volume" | "decrease the volume" => "volume\tdown",
        "mute" | "mute volume" => "volume\tmute",
        "torch on" | "flashlight on" | "turn on torch" | "turn on the torch"
        | "turn on flashlight" | "turn on the flashlight" | "turn on the flash light" => {
            "torch\ton"
        }
        "torch off" | "flashlight off" | "turn off torch" | "turn off the torch"
        | "turn off flashlight" | "turn off the flashlight" | "turn off the flash light" => {
            "torch\toff"
        }
        _ => "",
    };
    if !fixed.is_empty() {
        return fixed.to_string();
    }
    match w.as_slice() {
        ["open" | "launch", app @ ..] if !app.is_empty() => format!("open\t{}", app.join(" ")),
        ["call", name @ ..] if !name.is_empty() => format!("call\t{}", name.join(" ")),
        ["set", "alarm", ..] | ["set", "an" | "a", "alarm", ..] | ["wake", "me", ..] => {
            let start = w.iter().position(|x| *x == "at" || *x == "for");
            start
                .and_then(|i| time(&w[i + 1..]))
                .map(|t| format!("alarm\t{t}"))
                .unwrap_or_default()
        }
        _ => String::new(),
    }
}

#[cfg(test)]
mod tests {
    use super::parse;

    #[test]
    fn commands() {
        assert_eq!(parse("open you tube"), "open\tyou tube");
        assert_eq!(parse("please go back"), "back");
        assert_eq!(parse("turn on the torch"), "torch\ton");
        assert_eq!(parse("open notifications"), "notifications");
        assert_eq!(parse("call dad"), "call\tdad");
    }

    #[test]
    fn alarms() {
        assert_eq!(parse("set alarm for seven thirty p m"), "alarm\t19:30");
        assert_eq!(parse("wake me up at six"), "alarm\t06:00");
        assert_eq!(parse("set an alarm at six oh five a m"), "alarm\t06:05");
        assert_eq!(parse("set alarm for twelve a m"), "alarm\t00:00");
        assert_eq!(parse("set alarm for twenty one forty five"), "alarm\t21:45");
        assert_eq!(parse("set alarm for seven o'clock in the morning"), "alarm\t07:00");
        assert_eq!(parse("set alarm for tomorrow"), "");
    }

    #[test]
    fn ordinary_speech_is_not_a_command() {
        assert_eq!(parse("i will go back tomorrow"), "");
        assert_eq!(parse("open"), "");
        assert_eq!(parse("set a reminder at five"), "");
        assert_eq!(parse(""), "");
    }
}
