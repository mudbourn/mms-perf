// Java float semantics the density engine depends on.

pub fn jmin(a: f32, b: f32) -> f32 {
    if a.is_nan() || b.is_nan() {
        f32::NAN
    } else if a == 0.0 && b == 0.0 {
        if a.is_sign_negative() {
            a
        } else {
            b
        }
    } else if a < b {
        a
    } else {
        b
    }
}

pub fn jmax(a: f32, b: f32) -> f32 {
    if a.is_nan() || b.is_nan() {
        f32::NAN
    } else if a == 0.0 && b == 0.0 {
        if a.is_sign_negative() {
            b
        } else {
            a
        }
    } else if a > b {
        a
    } else {
        b
    }
}

// Mth.clamp for floats.
pub fn clamp(value: f32, min: f32, max: f32) -> f32 {
    if value < min {
        min
    } else {
        jmin(value, max)
    }
}

pub fn signum(x: f32) -> f32 {
    if x == 0.0 || x.is_nan() {
        x
    } else {
        1.0f32.copysign(x)
    }
}

pub fn floor_f64(v: f64) -> i32 {
    v.floor() as i32
}

pub fn floor_f32(v: f32) -> i32 {
    (v as f64).floor() as i32
}

pub fn floor_div(a: i32, b: i32) -> i32 {
    a.div_euclid(b) - if b < 0 && a.rem_euclid(b) != 0 { 1 } else { 0 }
}

pub fn floor_mod(a: i32, b: i32) -> i32 {
    a - floor_div(a, b) * b
}

pub fn lerp(alpha: f32, p0: f32, p1: f32) -> f32 {
    p0 + alpha * (p1 - p0)
}

pub fn lerp2(a1: f32, a2: f32, x00: f32, x10: f32, x01: f32, x11: f32) -> f32 {
    lerp(a2, lerp(a1, x00, x10), lerp(a1, x01, x11))
}

#[allow(clippy::too_many_arguments)]
pub fn lerp3(
    a1: f32,
    a2: f32,
    a3: f32,
    x000: f32,
    x100: f32,
    x010: f32,
    x110: f32,
    x001: f32,
    x101: f32,
    x011: f32,
    x111: f32,
) -> f32 {
    lerp(
        a3,
        lerp2(a1, a2, x000, x100, x010, x110),
        lerp2(a1, a2, x001, x101, x011, x111),
    )
}

pub fn smoothstep(x: f32) -> f32 {
    x * x * x * (x * (x * 6.0 - 15.0) + 10.0)
}

pub fn square(x: f32) -> f32 {
    x * x
}

pub fn cube(x: f32) -> f32 {
    x * x * x
}

pub fn sqrt(x: f32) -> f32 {
    (x as f64).sqrt() as f32
}

// Math.round(float) widened back to float.
pub fn round_half_up(x: f32) -> f32 {
    if x.is_nan() {
        return 0.0;
    }
    let r = ((x as f64) + 0.5).floor();
    (r.clamp(i32::MIN as f64, i32::MAX as f64) as i32) as f32
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn floor_div_and_mod_match_java() {
        assert_eq!(floor_div(-1, 4), -1);
        assert_eq!(floor_div(7, 4), 1);
        assert_eq!(floor_mod(-1, 4), 3);
        assert_eq!(floor_mod(-8, 8), 0);
        assert_eq!(floor_div(-8, 8), -1);
    }

    #[test]
    fn signum_keeps_zero() {
        assert_eq!(signum(0.0), 0.0);
        assert_eq!(signum(-3.0), -1.0);
        assert_eq!(signum(2.0), 1.0);
    }

    #[test]
    fn round_ties_go_up() {
        assert_eq!(round_half_up(2.5), 3.0);
        assert_eq!(round_half_up(-2.5), -2.0);
        assert_eq!(round_half_up(-2.6), -3.0);
    }
}
