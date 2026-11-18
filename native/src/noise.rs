use crate::jmath::{floor_f64, lerp3, smoothstep};

const GRADIENT: [[i32; 3]; 16] = [
    [1, 1, 0],
    [-1, 1, 0],
    [1, -1, 0],
    [-1, -1, 0],
    [1, 0, 1],
    [-1, 0, 1],
    [1, 0, -1],
    [-1, 0, -1],
    [0, 1, 1],
    [0, -1, 1],
    [0, 1, -1],
    [0, -1, -1],
    [1, 1, 0],
    [0, -1, 1],
    [-1, 1, 0],
    [0, -1, -1],
];

const ROUND_OFF: f64 = 3.3554432E7;

fn half_round_off() -> f64 {
    f64::from_bits(1.6777216E7f64.to_bits() - 1)
}

pub fn wrap(x: f64) -> f64 {
    if x >= -half_round_off() && x < half_round_off() {
        x
    } else {
        x - (x / ROUND_OFF + 0.5).floor() * ROUND_OFF
    }
}

#[derive(Clone)]
pub struct Perlin {
    pub perms: [u8; 256],
    pub offset: [f64; 3],
    pub smeared: bool,
    pub fudge_y_scale: f64,
}

impl Perlin {
    fn permute(&self, x: i32) -> i32 {
        (self.perms[(x & 0xFF) as usize] & 0xFF) as i32
    }

    fn grad(&self, x: i32) -> &'static [i32; 3] {
        &GRADIENT[(self.permute(x) & 15) as usize]
    }

    fn grad_dot(hash: i32, x: f32, y: f32, z: f32) -> f32 {
        let g = &GRADIENT[(hash & 15) as usize];
        g[0] as f32 * x + g[1] as f32 * y + g[2] as f32 * z
    }

    fn fudge(&self, original_y: f64, relative_y: f64) -> f64 {
        let limit = if original_y >= 0.0 && original_y < relative_y {
            original_y
        } else {
            relative_y
        };
        floor_f64(limit / self.fudge_y_scale + 1.0E-7f32 as f64) as f64 * self.fudge_y_scale
    }

    #[allow(clippy::too_many_arguments)]
    fn sample_and_lerp(&self, x: i32, y: i32, z: i32, rx: f32, ry: f32, rz: f32, original_ry: f32) -> f32 {
        let x0 = self.permute(x);
        let x1 = self.permute(x + 1);
        let xy00 = self.permute(x0 + y);
        let xy01 = self.permute(x0 + y + 1);
        let xy10 = self.permute(x1 + y);
        let xy11 = self.permute(x1 + y + 1);
        let d000 = Self::grad_dot(self.permute(xy00 + z), rx, ry, rz);
        let d100 = Self::grad_dot(self.permute(xy10 + z), rx - 1.0, ry, rz);
        let d010 = Self::grad_dot(self.permute(xy01 + z), rx, ry - 1.0, rz);
        let d110 = Self::grad_dot(self.permute(xy11 + z), rx - 1.0, ry - 1.0, rz);
        let d001 = Self::grad_dot(self.permute(xy00 + z + 1), rx, ry, rz - 1.0);
        let d101 = Self::grad_dot(self.permute(xy10 + z + 1), rx - 1.0, ry, rz - 1.0);
        let d011 = Self::grad_dot(self.permute(xy01 + z + 1), rx, ry - 1.0, rz - 1.0);
        let d111 = Self::grad_dot(self.permute(xy11 + z + 1), rx - 1.0, ry - 1.0, rz - 1.0);
        let xa = smoothstep(rx);
        let ya = smoothstep(original_ry);
        let za = smoothstep(rz);
        lerp3(xa, ya, za, d000, d100, d010, d110, d001, d101, d011, d111)
    }

    pub fn get(&self, ix: f64, iy: f64, iz: f64) -> f32 {
        let x = wrap(ix) + self.offset[0];
        let y = wrap(iy) + self.offset[1];
        let z = wrap(iz) + self.offset[2];
        let fx = floor_f64(x);
        let fy = floor_f64(y);
        let fz = floor_f64(z);
        let rx = (x - fx as f64) as f32;
        let ry_d = y - fy as f64;
        let rz = (z - fz as f64) as f32;
        if self.smeared {
            let fudged = (ry_d - self.fudge(iy, ry_d)) as f32;
            self.sample_and_lerp(fx, fy, fz, rx, fudged, rz, ry_d as f32)
        } else {
            let ry = ry_d as f32;
            self.sample_and_lerp(fx, fy, fz, rx, ry, rz, ry)
        }
    }

    // Adds amplitude times the noise of every volume point to out.
    #[allow(clippy::too_many_arguments)]
    pub fn add_to_volume(&self, out: &mut [f32], vol: &crate::density::Vol, xz_scale: f64, y_scale: f64, amplitude: f32) {
        let mut d = [0.0f32; 8];
        let mut gy = [0.0f32; 8];
        let mut index = 0usize;
        for iz in 0..vol.sz {
            let z = wrap(vol.block_z(iz) as f64 * xz_scale) + self.offset[2];
            let fz = floor_f64(z);
            let rz = (z - fz as f64) as f32;
            let az = smoothstep(rz);
            for ix in 0..vol.sx {
                let x = wrap(vol.block_x(ix) as f64 * xz_scale) + self.offset[0];
                let fx = floor_f64(x);
                let rx = (x - fx as f64) as f32;
                let x0 = self.permute(fx);
                let x1 = self.permute(fx + 1);
                let ax = smoothstep(rx);
                let mut last_fy = i32::MIN;
                for iy in 0..vol.sy {
                    let original_y = vol.block_y(iy) as f64 * y_scale;
                    let y = wrap(original_y) + self.offset[1];
                    let fy = floor_f64(y);
                    let ry_d = y - fy as f64;
                    let ay = smoothstep(ry_d as f32);
                    if last_fy != fy {
                        let xy00 = self.permute(x0 + fy);
                        let xy01 = self.permute(x0 + fy + 1);
                        let xy10 = self.permute(x1 + fy);
                        let xy11 = self.permute(x1 + fy + 1);
                        let corners = [
                            (self.grad(xy00 + fz), 0.0f32, 0.0f32),
                            (self.grad(xy10 + fz), 1.0, 0.0),
                            (self.grad(xy01 + fz), 0.0, 0.0),
                            (self.grad(xy11 + fz), 1.0, 0.0),
                            (self.grad(xy00 + fz + 1), 0.0, 1.0),
                            (self.grad(xy10 + fz + 1), 1.0, 1.0),
                            (self.grad(xy01 + fz + 1), 0.0, 1.0),
                            (self.grad(xy11 + fz + 1), 1.0, 1.0),
                        ];
                        for (i, (g, ox, oz)) in corners.iter().enumerate() {
                            d[i] = g[0] as f32 * (rx - ox) + g[2] as f32 * (rz - oz);
                            gy[i] = g[1] as f32;
                        }
                        last_fy = fy;
                    }
                    let ry = if self.smeared {
                        (ry_d - self.fudge(original_y, ry_d)) as f32
                    } else {
                        ry_d as f32
                    };
                    let value = amplitude
                        * lerp3(
                            ax,
                            ay,
                            az,
                            d[0] + gy[0] * ry,
                            d[1] + gy[1] * ry,
                            d[2] + gy[2] * (ry - 1.0),
                            d[3] + gy[3] * (ry - 1.0),
                            d[4] + gy[4] * ry,
                            d[5] + gy[5] * ry,
                            d[6] + gy[6] * (ry - 1.0),
                            d[7] + gy[7] * (ry - 1.0),
                        );
                    out[index] += value;
                    index += 1;
                }
            }
        }
    }
}

#[derive(Clone)]
pub struct Layer {
    pub noise: Perlin,
    pub frequency: f64,
    pub amplitude: f32,
}

#[derive(Clone, Default)]
pub struct Stack {
    pub layers: Vec<Layer>,
}

impl Stack {
    pub fn get(&self, x: f64, y: f64, z: f64) -> f32 {
        let mut value = 0.0f32;
        for layer in &self.layers {
            let f = layer.frequency;
            value += layer.amplitude * layer.noise.get(x * f, y * f, z * f);
        }
        value
    }

    pub fn add_to_volume(&self, out: &mut [f32], vol: &crate::density::Vol, xz_scale: f64, y_scale: f64, amplitude: f32) {
        for layer in &self.layers {
            let f = layer.frequency;
            layer
                .noise
                .add_to_volume(out, vol, xz_scale * f, y_scale * f, amplitude * layer.amplitude);
        }
    }
}

const F2: f64 = 0.3660254037844386;
const G2: f64 = 0.21132486540518713;

#[derive(Clone)]
pub struct Simplex {
    pub perms: [u8; 256],
    pub offset: [f64; 3],
}

impl Simplex {
    fn permute(&self, x: i32) -> i32 {
        (self.perms[(x & 0xFF) as usize] & 0xFF) as i32
    }

    fn corner(index: i32, x: f64, y: f64, z: f64, base: f64) -> f64 {
        let mut t0 = base - x * x - y * y - z * z;
        if t0 < 0.0 {
            0.0
        } else {
            t0 *= t0;
            let g = &GRADIENT[index as usize];
            t0 * t0 * (g[0] as f64 * x + g[1] as f64 * y + g[2] as f64 * z)
        }
    }

    pub fn get2(&self, xin_raw: f64, yin_raw: f64) -> f32 {
        let xin = xin_raw + self.offset[0];
        let yin = yin_raw + self.offset[1];
        let s = (xin + yin) * F2;
        let i = floor_f64(xin + s);
        let j = floor_f64(yin + s);
        let t = (i + j) as f64 * G2;
        let x0 = xin - (i as f64 - t);
        let y0 = yin - (j as f64 - t);
        let (i1, j1) = if x0 > y0 { (1, 0) } else { (0, 1) };
        let x1 = x0 - i1 as f64 + G2;
        let y1 = y0 - j1 as f64 + G2;
        let x2 = x0 - 1.0 + 2.0 * G2;
        let y2 = y0 - 1.0 + 2.0 * G2;
        let ii = i & 0xFF;
        let jj = j & 0xFF;
        let gi0 = self.permute(ii + self.permute(jj)) % 12;
        let gi1 = self.permute(ii + i1 + self.permute(jj + j1)) % 12;
        let gi2 = self.permute(ii + 1 + self.permute(jj + 1)) % 12;
        let n0 = Self::corner(gi0, x0, y0, 0.0, 0.5);
        let n1 = Self::corner(gi1, x1, y1, 0.0, 0.5);
        let n2 = Self::corner(gi2, x2, y2, 0.0, 0.5);
        (70.0 * (n0 + n1 + n2)) as f32
    }
}
