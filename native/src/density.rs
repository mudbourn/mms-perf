use crate::jmath::*;
use crate::noise::{Simplex, Stack};
use std::collections::HashMap;

#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Vol {
    pub sx: i32,
    pub sy: i32,
    pub sz: i32,
    pub min_x: i32,
    pub min_y: i32,
    pub min_z: i32,
    pub step_x: i32,
    pub step_y: i32,
    pub step_z: i32,
}

impl Vol {
    pub fn size(&self) -> usize {
        (self.sx as usize) * (self.sy as usize) * (self.sz as usize)
    }

    pub fn index(&self, x: i32, y: i32, z: i32) -> usize {
        (y + (x + z * self.sx) * self.sy) as usize
    }

    pub fn block_x(&self, x: i32) -> i32 {
        self.min_x + x * self.step_x
    }

    pub fn block_y(&self, y: i32) -> i32 {
        self.min_y + y * self.step_y
    }

    pub fn block_z(&self, z: i32) -> i32 {
        self.min_z + z * self.step_z
    }

    fn max_x(&self) -> i32 {
        self.min_x + self.sx * self.step_x - 1
    }

    fn max_y(&self) -> i32 {
        self.min_y + self.sy * self.step_y - 1
    }

    fn max_z(&self) -> i32 {
        self.min_z + self.sz * self.step_z - 1
    }

    fn index_of_block(&self, bx: i32, by: i32, bz: i32) -> Option<usize> {
        let rx = bx - self.min_x;
        let ry = by - self.min_y;
        let rz = bz - self.min_z;
        if self.step_x == 1 && self.step_y == 1 && self.step_z == 1 {
            if rx >= 0 && ry >= 0 && rz >= 0 && rx < self.sx && ry < self.sy && rz < self.sz {
                return Some(self.index(rx, ry, rz));
            }
        } else if rx >= 0
            && ry >= 0
            && rz >= 0
            && rx < self.sx * self.step_x
            && ry < self.sy * self.step_y
            && rz < self.sz * self.step_z
            && floor_mod(rx, self.step_x) == 0
            && floor_mod(ry, self.step_y) == 0
            && floor_mod(rz, self.step_z) == 0
        {
            return Some(self.index(
                floor_div(rx, self.step_x),
                floor_div(ry, self.step_y),
                floor_div(rz, self.step_z),
            ));
        }
        None
    }
}

#[derive(Clone, Copy)]
pub enum Bin {
    Add,
    Sub,
    Mul,
    Div,
    Min,
    Max,
}

#[derive(Clone, Copy)]
pub enum Un {
    Abs,
    Square,
    Cube,
    Sqrt,
    Leaky,
    Log,
    Negate,
    Reciprocal,
    Sign,
    Squeeze,
}

pub enum Node {
    Const(f32),
    Gradient {
        axis: u8,
        tiling: u8,
        from: i32,
        lo: i32,
        hi: i32,
        from_value: f32,
        factor: f32,
    },
    Dist {
        x: i32,
        y: i32,
        z: i32,
        metric: u8,
    },
    End {
        simplex: usize,
    },
    Noise {
        stack: usize,
        xz: f64,
        y: f64,
    },
    ShiftXz {
        sx: usize,
        sz: usize,
        stack: usize,
        xz: f64,
        y: f64,
    },
    ShiftXyz {
        sx: usize,
        sy: usize,
        sz: usize,
        stack: usize,
        xz: f64,
        y: f64,
    },
    ShiftB {
        stack: usize,
    },
    Bin {
        kind: Bin,
        l: usize,
        r: usize,
        bound: f32,
    },
    ConstBin {
        kind: Bin,
        input: usize,
        c: f32,
    },
    Unary {
        kind: Un,
        input: usize,
        f: f32,
    },
    Round {
        kind: u8,
        input: usize,
        multiple: Option<usize>,
    },
    PowConstBase {
        base: f64,
        exponent: usize,
    },
    PowConstExp {
        base: usize,
        exponent: f64,
    },
    Pow {
        base: usize,
        exponent: usize,
    },
    Lerp {
        alpha: usize,
        first: Arg,
        second: Arg,
    },
    Clamp {
        input: usize,
        min: f32,
        max: f32,
    },
    RangeChoice {
        input: usize,
        min: f32,
        max: f32,
        in_range: Arg,
        out_range: Arg,
    },
    Select {
        input: usize,
        thresholds: Vec<f32>,
        children: Vec<usize>,
    },
    Spline {
        root: usize,
        coords: Vec<usize>,
    },
    Top {
        density: usize,
        upper: usize,
        lower: i32,
        cell: i32,
    },
    Interp {
        input: usize,
        cxz: i32,
        cy: i32,
    },
    SliceX {
        input: usize,
        x: i32,
    },
    SliceY {
        input: usize,
        y: i32,
    },
    SliceZ {
        input: usize,
        z: i32,
    },
    SliceXz {
        input: usize,
        x: i32,
        z: i32,
    },
    Cache {
        input: usize,
        id: usize,
    },
}

#[derive(Clone, Copy)]
pub enum Arg {
    Node(usize),
    Const(f32),
}

pub enum Spline {
    Const(f32),
    Multi {
        coord: usize,
        locations: Vec<f32>,
        derivatives: Vec<f32>,
        values: Vec<usize>,
    },
}

pub struct Net {
    pub nodes: Vec<Node>,
    pub stacks: Vec<Stack>,
    pub simplexes: Vec<Simplex>,
    pub splines: Vec<Spline>,
    pub root: usize,
}

#[derive(Default)]
struct Cell {
    vol: Option<Vol>,
    buffer: Option<Vec<f32>>,
    key: Option<(i32, i32, i32)>,
    value: f32,
}

pub struct Ctx {
    cells: HashMap<usize, Cell>,
}

impl Ctx {
    pub fn new() -> Self {
        Ctx { cells: HashMap::new() }
    }
}

impl Default for Ctx {
    fn default() -> Self {
        Self::new()
    }
}

fn gradient_compute(axis_value: i32, tiling: u8, from: i32, lo: i32, hi: i32, from_value: f32, factor: f32) -> f32 {
    match tiling {
        0 => {
            let rel = axis_value.clamp(lo, hi) - from;
            from_value + rel as f32 * factor
        }
        1 => from_value + floor_mod(axis_value - from, lo) as f32 * factor,
        _ => {
            let range = lo;
            let rel = axis_value - from;
            let tile = floor_div(rel, range);
            let local = rel - tile * range;
            if tile & 1 == 0 {
                from_value + local as f32 * factor
            } else {
                from_value + (range - local) as f32 * factor
            }
        }
    }
}

fn metric_compute(metric: u8, dx: f32, dy: f32, dz: f32) -> f32 {
    match metric {
        0 => sqrt(dx * dx + dy * dy + dz * dz),
        1 => dx * dx + dy * dy + dz * dz,
        2 => dx.abs() + dy.abs() + dz.abs(),
        _ => jmax(jmax(dx.abs(), dy.abs()), dz.abs()),
    }
}

fn round_to_integer(input: f32, kind: u8) -> f32 {
    match kind {
        0 => (input as f64).floor() as f32,
        1 => round_half_up(input),
        2 => (input as f64).ceil() as f32,
        _ => {
            if input > 0.0 {
                (input as f64).floor() as f32
            } else {
                (input as f64).ceil() as f32
            }
        }
    }
}

fn leaky(factor: f32, input: f32) -> f32 {
    if input > 0.0 {
        input
    } else {
        input * factor
    }
}

fn squeeze(input: f32) -> f32 {
    let c = clamp(input, -1.0, 1.0);
    c / 2.0 - cube(c) / 24.0
}

fn unary(kind: Un, f: f32, v: f32) -> f32 {
    match kind {
        Un::Abs => v.abs(),
        Un::Square => square(v),
        Un::Cube => cube(v),
        Un::Sqrt => sqrt(v),
        Un::Leaky => leaky(f, v),
        Un::Log => (v as f64).ln() as f32,
        Un::Negate => -v,
        Un::Reciprocal => 1.0 / v,
        Un::Sign => signum(v),
        Un::Squeeze => squeeze(v),
    }
}

fn const_bin(kind: Bin, c: f32, v: f32) -> f32 {
    match kind {
        Bin::Add => v + c,
        Bin::Sub => c - v,
        Bin::Mul => v * c,
        Bin::Div => c / v,
        Bin::Min => {
            if c < v {
                c
            } else {
                v
            }
        }
        Bin::Max => {
            if c > v {
                c
            } else {
                v
            }
        }
    }
}

impl Net {
    fn arg_vol(&self, ctx: &mut Ctx, arg: Arg, vol: &Vol) -> Vec<f32> {
        match arg {
            Arg::Node(n) => self.vol(ctx, n, vol),
            Arg::Const(c) => vec![c; vol.size()],
        }
    }

    // Samples a node over a volume the way the compiled sampler does.
    pub fn vol(&self, ctx: &mut Ctx, n: usize, v: &Vol) -> Vec<f32> {
        let size = v.size();
        match &self.nodes[n] {
            Node::Const(c) => vec![*c; size],
            Node::Gradient {
                axis,
                tiling,
                from,
                lo,
                hi,
                from_value,
                factor,
            } => {
                let mut out = vec![0.0f32; size];
                for z in 0..v.sz {
                    for x in 0..v.sx {
                        for y in 0..v.sy {
                            let coord = match axis {
                                0 => v.block_x(x),
                                1 => v.block_y(y),
                                _ => v.block_z(z),
                            };
                            out[v.index(x, y, z)] =
                                gradient_compute(coord, *tiling, *from, *lo, *hi, *from_value, *factor);
                        }
                    }
                }
                out
            }
            Node::Dist { x, y, z, metric } => {
                let mut out = vec![0.0f32; size];
                let mut i = 0;
                for iz in 0..v.sz {
                    for ix in 0..v.sx {
                        for iy in 0..v.sy {
                            out[i] = metric_compute(
                                *metric,
                                (*x - v.block_x(ix)) as f32,
                                (*y - v.block_y(iy)) as f32,
                                (*z - v.block_z(iz)) as f32,
                            );
                            i += 1;
                        }
                    }
                }
                out
            }
            Node::End { simplex } => {
                let mut out = vec![0.0f32; size];
                for z in 0..v.sz {
                    for x in 0..v.sx {
                        let value = self.end_value(*simplex, v.block_x(x), v.block_z(z));
                        let start = v.index(x, 0, z);
                        for y in 0..v.sy as usize {
                            out[start + y] = value;
                        }
                    }
                }
                out
            }
            Node::Noise { stack, xz, y } => {
                let mut out = vec![0.0f32; size];
                self.stacks[*stack].add_to_volume(&mut out, v, *xz, *y, 1.0);
                out
            }
            Node::ShiftXz { sx, sz, stack, xz, y } => {
                let mut out = self.vol(ctx, *sx, v);
                let shift_z = self.vol(ctx, *sz, v);
                let noise = &self.stacks[*stack];
                let mut index = 0;
                for iz in 0..v.sz {
                    let base_z = v.block_z(iz) as f64 * *xz;
                    for ix in 0..v.sx {
                        let base_x = v.block_x(ix) as f64 * *xz;
                        for iy in 0..v.sy {
                            let nx = base_x + out[index] as f64;
                            let ny = v.block_y(iy) as f64 * *y;
                            let nz = base_z + shift_z[index] as f64;
                            out[index] = noise.get(nx, ny, nz);
                            index += 1;
                        }
                    }
                }
                out
            }
            Node::ShiftXyz { sx, sy, sz, stack, xz, y } => {
                let mut out = self.vol(ctx, *sx, v);
                let shift_y = self.vol(ctx, *sy, v);
                let shift_z = self.vol(ctx, *sz, v);
                let noise = &self.stacks[*stack];
                let mut index = 0;
                for iz in 0..v.sz {
                    let base_z = v.block_z(iz) as f64 * *xz;
                    for ix in 0..v.sx {
                        let base_x = v.block_x(ix) as f64 * *xz;
                        for iy in 0..v.sy {
                            let nx = base_x + out[index] as f64;
                            let ny = v.block_y(iy) as f64 * *y + shift_y[index] as f64;
                            let nz = base_z + shift_z[index] as f64;
                            out[index] = noise.get(nx, ny, nz);
                            index += 1;
                        }
                    }
                }
                out
            }
            Node::ShiftB { stack } => {
                let t = Vol {
                    sx: v.sz,
                    sy: v.sx,
                    sz: 1,
                    min_x: v.min_z,
                    min_y: v.min_x,
                    min_z: 0,
                    step_x: v.step_z,
                    step_y: v.step_x,
                    step_z: 1,
                };
                let mut buffer = vec![0.0f32; t.size()];
                self.stacks[*stack].add_to_volume(&mut buffer, &t, 0.25, 0.25, 4.0);
                let mut out = vec![0.0f32; size];
                for z in 0..v.sz {
                    for x in 0..v.sx {
                        let value = buffer[t.index(z, x, 0)];
                        let start = v.index(x, 0, z);
                        for y in 0..v.sy as usize {
                            out[start + y] = value;
                        }
                    }
                }
                out
            }
            Node::Bin { kind, l, r, .. } => {
                let mut out = self.vol(ctx, *l, v);
                let right = self.vol(ctx, *r, v);
                for i in 0..size {
                    let rv = right[i];
                    match kind {
                        Bin::Add => out[i] += rv,
                        Bin::Sub => out[i] += -rv,
                        Bin::Mul => out[i] *= rv,
                        Bin::Div => out[i] /= rv,
                        Bin::Min => {
                            if rv < out[i] {
                                out[i] = rv;
                            }
                        }
                        Bin::Max => {
                            if rv > out[i] {
                                out[i] = rv;
                            }
                        }
                    }
                }
                out
            }
            Node::ConstBin {
                kind,
                input,
                c,
            } => {
                let mut out = self.vol(ctx, *input, v);
                for x in out.iter_mut() {
                    *x = const_bin(*kind, *c, *x);
                }
                out
            }
            Node::Unary { kind, input, f } => {
                let mut out = self.vol(ctx, *input, v);
                for x in out.iter_mut() {
                    *x = unary(*kind, *f, *x);
                }
                out
            }
            Node::Round { kind, input, multiple } => {
                let mut out = self.vol(ctx, *input, v);
                match multiple {
                    None => {
                        for x in out.iter_mut() {
                            *x = round_to_integer(*x, *kind);
                        }
                    }
                    Some(m) => {
                        let mb = self.vol(ctx, *m, v);
                        for i in 0..size {
                            out[i] = round_apply(*kind, out[i], mb[i]);
                        }
                    }
                }
                out
            }
            Node::PowConstBase { base, exponent } => {
                let mut out = self.vol(ctx, *exponent, v);
                for x in out.iter_mut() {
                    *x = base.powf(*x as f64) as f32;
                }
                out
            }
            Node::PowConstExp { base, exponent } => {
                let mut out = self.vol(ctx, *base, v);
                for x in out.iter_mut() {
                    *x = (*x as f64).powf(*exponent) as f32;
                }
                out
            }
            Node::Pow { base, exponent } => {
                let mut out = self.vol(ctx, *base, v);
                let eb = self.vol(ctx, *exponent, v);
                for i in 0..size {
                    out[i] = (out[i] as f64).powf(eb[i] as f64) as f32;
                }
                out
            }
            Node::Lerp { alpha, first, second } => {
                let mut out = self.vol(ctx, *alpha, v);
                let fb = self.arg_vol(ctx, *first, v);
                let sb = self.arg_vol(ctx, *second, v);
                for i in 0..size {
                    let a = out[i];
                    out[i] = if a == 0.0 {
                        fb[i]
                    } else if a == 1.0 {
                        sb[i]
                    } else {
                        lerp(a, fb[i], sb[i])
                    };
                }
                out
            }
            Node::Clamp { input, min, max } => {
                let mut out = self.vol(ctx, *input, v);
                for x in out.iter_mut() {
                    *x = clamp(*x, *min, *max);
                }
                out
            }
            Node::RangeChoice {
                input,
                min,
                max,
                in_range,
                out_range,
            } => {
                let ib = self.vol(ctx, *input, v);
                let inb = self.arg_vol(ctx, *in_range, v);
                let outb = self.arg_vol(ctx, *out_range, v);
                let mut out = inb;
                for i in 0..size {
                    let value = ib[i];
                    if !(value >= *min) || !(value < *max) {
                        out[i] = outb[i];
                    }
                }
                out
            }
            Node::Select {
                input,
                thresholds,
                children,
            } => {
                let mut out = self.vol(ctx, *input, v);
                let buffers: Vec<Vec<f32>> = children.iter().map(|c| self.vol(ctx, *c, v)).collect();
                for i in 0..size {
                    let index = select_index(thresholds, children.len(), out[i]);
                    out[i] = buffers[index][i];
                }
                out
            }
            Node::Spline { root, coords } => {
                let mut buffers: Vec<Option<Vec<f32>>> = vec![None; coords.len()];
                let mut out = vec![0.0f32; size];
                for i in 0..size {
                    out[i] = self.spline_vol(ctx, *root, coords, &mut buffers, v, i);
                }
                out
            }
            Node::Top {
                density,
                upper,
                lower,
                cell,
            } => {
                let mut out = self.vol(ctx, *upper, v);
                let mut index = 0;
                for iz in 0..v.sz {
                    let bz = v.block_z(iz);
                    for ix in 0..v.sx {
                        let bx = v.block_x(ix);
                        let ub = out[index];
                        out[index] = self.find_surface(ctx, *density, bx, bz, ub, *lower, *cell) as f32;
                        index += 1;
                    }
                }
                out
            }
            Node::Interp { input, cxz, cy } => self.interp_vol(ctx, *input, *cxz, *cy, v),
            Node::SliceX { input, x } => {
                if v.sx == 1 && v.min_x == *x {
                    return self.vol(ctx, *input, v);
                }
                let iv = Vol {
                    sx: 1,
                    sy: v.sy,
                    sz: v.sz,
                    min_x: *x,
                    min_y: v.min_y,
                    min_z: v.min_z,
                    step_x: v.step_x,
                    step_y: v.step_y,
                    step_z: v.step_z,
                };
                let ib = self.vol(ctx, *input, &iv);
                let mut out = vec![0.0f32; size];
                let mut index = 0;
                for z in 0..v.sz {
                    for _x in 0..v.sx {
                        for y in 0..v.sy {
                            out[index] = ib[iv.index(0, y, z)];
                            index += 1;
                        }
                    }
                }
                out
            }
            Node::SliceY { input, y } => {
                if v.sy == 1 && v.min_y == *y {
                    return self.vol(ctx, *input, v);
                }
                let iv = Vol {
                    sx: v.sx,
                    sy: 1,
                    sz: v.sz,
                    min_x: v.min_x,
                    min_y: *y,
                    min_z: v.min_z,
                    step_x: v.step_x,
                    step_y: v.step_y,
                    step_z: v.step_z,
                };
                let ib = self.vol(ctx, *input, &iv);
                let mut out = vec![0.0f32; size];
                for z in 0..v.sz {
                    for x in 0..v.sx {
                        let value = ib[iv.index(x, 0, z)];
                        let start = v.index(x, 0, z);
                        for yy in 0..v.sy as usize {
                            out[start + yy] = value;
                        }
                    }
                }
                out
            }
            Node::SliceZ { input, z } => {
                if v.sz == 1 && v.min_z == *z {
                    return self.vol(ctx, *input, v);
                }
                let iv = Vol {
                    sx: v.sx,
                    sy: v.sy,
                    sz: 1,
                    min_x: v.min_x,
                    min_y: v.min_y,
                    min_z: *z,
                    step_x: v.step_x,
                    step_y: v.step_y,
                    step_z: v.step_z,
                };
                let ib = self.vol(ctx, *input, &iv);
                let mut out = vec![0.0f32; size];
                let mut index = 0;
                for _z in 0..v.sz {
                    for x in 0..v.sx {
                        for y in 0..v.sy {
                            out[index] = ib[iv.index(x, y, 0)];
                            index += 1;
                        }
                    }
                }
                out
            }
            Node::SliceXz { input, x, z } => {
                if v.sx == 1 && v.sz == 1 && v.min_x == *x && v.min_z == *z {
                    return self.vol(ctx, *input, v);
                }
                let iv = Vol {
                    sx: 1,
                    sy: v.sy,
                    sz: 1,
                    min_x: *x,
                    min_y: v.min_y,
                    min_z: *z,
                    step_x: v.step_x,
                    step_y: v.step_y,
                    step_z: v.step_z,
                };
                let ib = self.vol(ctx, *input, &iv);
                let mut out = vec![0.0f32; size];
                for y in 0..v.sy {
                    let value = ib[iv.index(0, y, 0)];
                    let mut index = v.index(0, y, 0);
                    for _z in 0..v.sz {
                        for _x in 0..v.sx {
                            out[index] = value;
                            index += v.sy as usize;
                        }
                    }
                }
                out
            }
            Node::Cache { input, id } => {
                let reuse = matches!(
                    ctx.cells.get(id),
                    Some(Cell { vol: Some(cv), buffer: Some(_), .. }) if cv == v
                );
                if !reuse {
                    let computed = self.vol(ctx, *input, v);
                    let cell = ctx.cells.entry(*id).or_default();
                    cell.vol = Some(*v);
                    cell.buffer = Some(computed);
                }
                ctx.cells[id].buffer.clone().unwrap_or_default()
            }
        }
    }

    fn end_value(&self, simplex: usize, block_x: i32, block_z: i32) -> f32 {
        (self.end_height(simplex, block_x / 8, block_z / 8) - 8.0) / 128.0
    }

    fn end_height(&self, simplex: usize, section_x: i32, section_z: i32) -> f32 {
        let noise = &self.simplexes[simplex];
        let chunk_x = section_x / 2;
        let chunk_z = section_z / 2;
        let sub_x = section_x % 2;
        let sub_z = section_z % 2;
        let mut doffs = -100.0f32;
        for xo in -12i32..=12 {
            for zo in -12i32..=12 {
                let tx = (chunk_x + xo) as i64;
                let tz = (chunk_z + zo) as i64;
                if tx * tx + tz * tz > 4096 && noise.get2(tx as f64, tz as f64) < -0.9 {
                    let size = (((tx as f32).abs() * 3439.0 + (tz as f32).abs() * 147.0) % 13.0) + 9.0;
                    let xd = (sub_x - xo * 2) as f32;
                    let zd = (sub_z - zo * 2) as f32;
                    let mut nd = 100.0 - sqrt(xd * xd + zd * zd) * size;
                    nd = clamp(nd, -100.0, 80.0);
                    doffs = jmax(doffs, nd);
                }
            }
        }
        doffs
    }

    fn find_surface(&self, ctx: &mut Ctx, density: usize, x: i32, z: i32, upper: f32, lower: i32, cell: i32) -> i32 {
        let top = floor_f32(upper / cell as f32) * cell;
        if top <= lower {
            return lower;
        }
        let mut probe = top;
        while probe >= lower {
            if self.val(ctx, density, x, probe, z) > 0.0 {
                return probe;
            }
            probe -= cell;
        }
        lower
    }

    fn interp_vol(&self, ctx: &mut Ctx, input: usize, cxz: i32, cy: i32, v: &Vol) -> Vec<f32> {
        let aligned = (v.step_x == cxz || v.sx == 1)
            && (v.step_y == cy || v.sy == 1)
            && (v.step_z == cxz || v.sz == 1)
            && floor_mod(v.min_x, cxz) == 0
            && floor_mod(v.min_y, cy) == 0
            && floor_mod(v.min_z, cxz) == 0;
        if aligned {
            return self.vol(ctx, input, v);
        }
        if v.step_x == 1 && v.step_y == 1 && v.step_z == 1 {
            return self.interp_block_step(ctx, input, cxz, cy, v);
        }
        let block = Vol {
            sx: v.sx * v.step_x,
            sy: v.sy * v.step_y,
            sz: v.sz * v.step_z,
            min_x: v.min_x,
            min_y: v.min_y,
            min_z: v.min_z,
            step_x: 1,
            step_y: 1,
            step_z: 1,
        };
        let buffer = self.interp_block_step(ctx, input, cxz, cy, &block);
        let mut out = vec![0.0f32; v.size()];
        for z in 0..v.sz {
            for x in 0..v.sx {
                for y in 0..v.sy {
                    out[v.index(x, y, z)] = buffer[block.index(x * v.step_x, y * v.step_y, z * v.step_z)];
                }
            }
        }
        out
    }

    fn interp_block_step(&self, ctx: &mut Ctx, input: usize, cxz: i32, cy: i32, v: &Vol) -> Vec<f32> {
        let min_cx = floor_div(v.min_x, cxz);
        let min_cy = floor_div(v.min_y, cy);
        let min_cz = floor_div(v.min_z, cxz);
        let max_cx = floor_div(v.max_x(), cxz);
        let max_cy = floor_div(v.max_y(), cy);
        let max_cz = floor_div(v.max_z(), cxz);
        let cnt_x = max_cx - min_cx + 1;
        let cnt_y = max_cy - min_cy + 1;
        let cnt_z = max_cz - min_cz + 1;
        let cell = Vol {
            sx: if floor_mod(v.max_x(), cxz) == 0 { cnt_x } else { cnt_x + 1 },
            sy: if floor_mod(v.max_y(), cy) == 0 { cnt_y } else { cnt_y + 1 },
            sz: if floor_mod(v.max_z(), cxz) == 0 { cnt_z } else { cnt_z + 1 },
            min_x: min_cx * cxz,
            min_y: min_cy * cy,
            min_z: min_cz * cxz,
            step_x: cxz,
            step_y: cy,
            step_z: cxz,
        };
        let cb = self.vol(ctx, input, &cell);
        let mut out = vec![0.0f32; v.size()];
        let inv_xz = 1.0f32 / cxz as f32;
        let inv_y = 1.0f32 / cy as f32;
        for cz in 0..cnt_z {
            let nz = (cz + 1).min(cell.sz - 1);
            for cx in 0..cnt_x {
                let nx = (cx + 1).min(cell.sx - 1);
                let mut v000 = cb[cell.index(cx, 0, cz)];
                let mut v100 = cb[cell.index(nx, 0, cz)];
                let mut v001 = cb[cell.index(cx, 0, nz)];
                let mut v101 = cb[cell.index(nx, 0, nz)];
                for cyi in 0..cnt_y {
                    let ny = (cyi + 1).min(cell.sy - 1);
                    let v010 = cb[cell.index(cx, ny, cz)];
                    let v110 = cb[cell.index(nx, ny, cz)];
                    let v011 = cb[cell.index(cx, ny, nz)];
                    let v111 = cb[cell.index(nx, ny, nz)];
                    let ox = cell.block_x(cx) - v.min_x;
                    let oy = cell.block_y(cyi) - v.min_y;
                    let oz = cell.block_z(cz) - v.min_z;
                    let x0 = (-ox).max(0);
                    let y0 = (-oy).max(0);
                    let z0 = (-oz).max(0);
                    let x1 = cxz.min(v.sx - ox) - 1;
                    let y1 = cy.min(v.sy - oy) - 1;
                    let z1 = cxz.min(v.sz - oz) - 1;
                    for z in z0..=z1 {
                        let out_z = oz + z;
                        let alpha_z = z as f32 * inv_xz;
                        let v00 = lerp(alpha_z, v000, v001);
                        let v01 = lerp(alpha_z, v010, v011);
                        let v10 = lerp(alpha_z, v100, v101);
                        let v11 = lerp(alpha_z, v110, v111);
                        for x in x0..=x1 {
                            let out_x = ox + x;
                            let alpha_x = x as f32 * inv_xz;
                            let a0 = lerp(alpha_x, v00, v10);
                            let a1 = lerp(alpha_x, v01, v11);
                            let step = (a1 - a0) * inv_y;
                            let mut value = a0 + step * y0 as f32;
                            let mut index = v.index(out_x, oy + y0, out_z);
                            for _y in y0..=y1 {
                                out[index] = value;
                                index += 1;
                                value += step;
                            }
                        }
                    }
                    v000 = v010;
                    v100 = v110;
                    v001 = v011;
                    v101 = v111;
                }
            }
        }
        out
    }

    fn spline_vol(
        &self,
        ctx: &mut Ctx,
        spline: usize,
        coords: &[usize],
        buffers: &mut Vec<Option<Vec<f32>>>,
        v: &Vol,
        index: usize,
    ) -> f32 {
        match &self.splines[spline] {
            Spline::Const(c) => *c,
            Spline::Multi {
                coord,
                locations,
                derivatives,
                values,
            } => {
                if buffers[*coord].is_none() {
                    let b = self.vol(ctx, coords[*coord], v);
                    buffers[*coord] = Some(b);
                }
                let input = buffers[*coord].as_ref().map(|b| b[index]).unwrap_or(0.0);
                self.spline_apply(input, locations, derivatives, values, &mut |child| {
                    self.spline_vol(ctx, child, coords, buffers, v, index)
                })
            }
        }
    }

    fn spline_val(
        &self,
        ctx: &mut Ctx,
        spline: usize,
        coords: &[usize],
        cached: &mut Vec<f32>,
        x: i32,
        y: i32,
        z: i32,
    ) -> f32 {
        match &self.splines[spline] {
            Spline::Const(c) => *c,
            Spline::Multi {
                coord,
                locations,
                derivatives,
                values,
            } => {
                let mut input = cached[*coord];
                if input.is_nan() {
                    input = self.val(ctx, coords[*coord], x, y, z);
                    cached[*coord] = input;
                }
                self.spline_apply(input, locations, derivatives, values, &mut |child| {
                    self.spline_val(ctx, child, coords, cached, x, y, z)
                })
            }
        }
    }

    fn spline_apply(
        &self,
        input: f32,
        locations: &[f32],
        derivatives: &[f32],
        values: &[usize],
        child: &mut dyn FnMut(usize) -> f32,
    ) -> f32 {
        let n = locations.len();
        let start = binary_search(n, |i| input < locations[i]) as i32 - 1;
        let last = n as i32 - 1;
        let extend = |value: f32, idx: usize| {
            let d = derivatives[idx];
            if d == 0.0 {
                value
            } else {
                value + d * (input - locations[idx])
            }
        };
        if start < 0 {
            let y = child(values[0]);
            return extend(y, 0);
        }
        if start == last {
            let y = child(values[last as usize]);
            return extend(y, last as usize);
        }
        let s = start as usize;
        let x1 = locations[s];
        let x2 = locations[s + 1];
        let t = (input - x1) / (x2 - x1);
        let d1 = derivatives[s];
        let d2 = derivatives[s + 1];
        let y1 = child(values[s]);
        let y2 = child(values[s + 1]);
        let a = d1 * (x2 - x1) - (y2 - y1);
        let b = -d2 * (x2 - x1) + (y2 - y1);
        lerp(t, y1, y2) + t * (1.0 - t) * lerp(t, a, b)
    }

    // Samples one block position the way the compiled sampler does.
    pub fn val(&self, ctx: &mut Ctx, n: usize, x: i32, y: i32, z: i32) -> f32 {
        match &self.nodes[n] {
            Node::Const(c) => *c,
            Node::Gradient {
                axis,
                tiling,
                from,
                lo,
                hi,
                from_value,
                factor,
            } => {
                let coord = match axis {
                    0 => x,
                    1 => y,
                    _ => z,
                };
                gradient_compute(coord, *tiling, *from, *lo, *hi, *from_value, *factor)
            }
            Node::Dist { x: px, y: py, z: pz, metric } => {
                metric_compute(*metric, (*px - x) as f32, (*py - y) as f32, (*pz - z) as f32)
            }
            Node::End { simplex } => self.end_value(*simplex, x, z),
            Node::Noise { stack, xz, y: ys } => {
                self.stacks[*stack].get(x as f64 * *xz, y as f64 * *ys, z as f64 * *xz)
            }
            Node::ShiftXz { sx, sz, stack, xz, y: ys } => {
                let nx = x as f64 * *xz + self.val(ctx, *sx, x, y, z) as f64;
                let ny = y as f64 * *ys;
                let nz = z as f64 * *xz + self.val(ctx, *sz, x, y, z) as f64;
                self.stacks[*stack].get(nx, ny, nz)
            }
            Node::ShiftXyz { sx, sy, sz, stack, xz, y: ys } => {
                let nx = x as f64 * *xz + self.val(ctx, *sx, x, y, z) as f64;
                let ny = y as f64 * *ys + self.val(ctx, *sy, x, y, z) as f64;
                let nz = z as f64 * *xz + self.val(ctx, *sz, x, y, z) as f64;
                self.stacks[*stack].get(nx, ny, nz)
            }
            Node::ShiftB { stack } => self.stacks[*stack].get(z as f64 * 0.25, x as f64 * 0.25, 0.0) * 4.0,
            Node::Bin { kind, l, r, bound } => {
                let left = self.val(ctx, *l, x, y, z);
                match kind {
                    Bin::Add => left + self.val(ctx, *r, x, y, z),
                    Bin::Sub => left - self.val(ctx, *r, x, y, z),
                    Bin::Mul => {
                        if left == 0.0 {
                            0.0
                        } else {
                            left * self.val(ctx, *r, x, y, z)
                        }
                    }
                    Bin::Div => {
                        if left == 0.0 {
                            0.0
                        } else {
                            left / self.val(ctx, *r, x, y, z)
                        }
                    }
                    Bin::Min => {
                        if left <= *bound {
                            left
                        } else {
                            jmin(left, self.val(ctx, *r, x, y, z))
                        }
                    }
                    Bin::Max => {
                        if left >= *bound {
                            left
                        } else {
                            jmax(left, self.val(ctx, *r, x, y, z))
                        }
                    }
                }
            }
            Node::ConstBin {
                kind,
                input,
                c,
            } => {
                let value = self.val(ctx, *input, x, y, z);
                match kind {
                    Bin::Min => jmin(value, *c),
                    Bin::Max => jmax(value, *c),
                    _ => const_bin(*kind, *c, value),
                }
            }
            Node::Unary { kind, input, f } => unary(*kind, *f, self.val(ctx, *input, x, y, z)),
            Node::Round { kind, input, multiple } => {
                let value = self.val(ctx, *input, x, y, z);
                match multiple {
                    None => round_to_integer(value, *kind),
                    Some(m) => {
                        let mv = self.val(ctx, *m, x, y, z);
                        round_apply(*kind, value, mv)
                    }
                }
            }
            Node::PowConstBase { base, exponent } => {
                base.powf(self.val(ctx, *exponent, x, y, z) as f64) as f32
            }
            Node::PowConstExp { base, exponent } => {
                (self.val(ctx, *base, x, y, z) as f64).powf(*exponent) as f32
            }
            Node::Pow { base, exponent } => {
                let b = self.val(ctx, *base, x, y, z);
                let e = self.val(ctx, *exponent, x, y, z);
                (b as f64).powf(e as f64) as f32
            }
            Node::Lerp { alpha, first, second } => {
                let a = self.val(ctx, *alpha, x, y, z);
                if a == 0.0 {
                    self.arg_val(ctx, *first, x, y, z)
                } else if a == 1.0 {
                    self.arg_val(ctx, *second, x, y, z)
                } else {
                    let f = self.arg_val(ctx, *first, x, y, z);
                    let s = self.arg_val(ctx, *second, x, y, z);
                    lerp(a, f, s)
                }
            }
            Node::Clamp { input, min, max } => clamp(self.val(ctx, *input, x, y, z), *min, *max),
            Node::RangeChoice {
                input,
                min,
                max,
                in_range,
                out_range,
            } => {
                let value = self.val(ctx, *input, x, y, z);
                if value >= *min && value < *max {
                    self.arg_val(ctx, *in_range, x, y, z)
                } else {
                    self.arg_val(ctx, *out_range, x, y, z)
                }
            }
            Node::Select {
                input,
                thresholds,
                children,
            } => {
                let value = self.val(ctx, *input, x, y, z);
                let index = select_index(thresholds, children.len(), value);
                self.val(ctx, children[index], x, y, z)
            }
            Node::Spline { root, coords } => {
                let mut cached = vec![f32::NAN; coords.len()];
                self.spline_val(ctx, *root, coords, &mut cached, x, y, z)
            }
            Node::Top {
                density,
                upper,
                lower,
                cell,
            } => {
                let ub = self.val(ctx, *upper, x, y, z);
                self.find_surface(ctx, *density, x, z, ub, *lower, *cell) as f32
            }
            Node::Interp { input, cxz, cy } => {
                let xc = floor_mod(x, *cxz);
                let yc = floor_mod(y, *cy);
                let zc = floor_mod(z, *cxz);
                if xc == 0 && yc == 0 && zc == 0 {
                    return self.val(ctx, *input, x, y, z);
                }
                let vol = Vol {
                    sx: 2,
                    sy: 2,
                    sz: 2,
                    min_x: x - xc,
                    min_y: y - yc,
                    min_z: z - zc,
                    step_x: *cxz,
                    step_y: *cy,
                    step_z: *cxz,
                };
                let b = self.vol(ctx, *input, &vol);
                lerp3(
                    xc as f32 / *cxz as f32,
                    yc as f32 / *cy as f32,
                    zc as f32 / *cxz as f32,
                    b[vol.index(0, 0, 0)],
                    b[vol.index(1, 0, 0)],
                    b[vol.index(0, 1, 0)],
                    b[vol.index(1, 1, 0)],
                    b[vol.index(0, 0, 1)],
                    b[vol.index(1, 0, 1)],
                    b[vol.index(0, 1, 1)],
                    b[vol.index(1, 1, 1)],
                )
            }
            Node::SliceX { input, x: sx } => self.val(ctx, *input, *sx, y, z),
            Node::SliceY { input, y: sy } => self.val(ctx, *input, x, *sy, z),
            Node::SliceZ { input, z: sz } => self.val(ctx, *input, x, y, *sz),
            Node::SliceXz { input, x: sx, z: sz } => self.val(ctx, *input, *sx, y, *sz),
            Node::Cache { input, id } => {
                if let Some(cell) = ctx.cells.get(id) {
                    if cell.key == Some((x, y, z)) && !cell.value.is_nan() {
                        return cell.value;
                    }
                    if let (Some(cv), Some(buffer)) = (&cell.vol, &cell.buffer) {
                        if let Some(index) = cv.index_of_block(x, y, z) {
                            return buffer[index];
                        }
                    }
                }
                let value = self.val(ctx, *input, x, y, z);
                let cell = ctx.cells.entry(*id).or_default();
                cell.key = Some((x, y, z));
                cell.value = value;
                value
            }
        }
    }

    fn arg_val(&self, ctx: &mut Ctx, arg: Arg, x: i32, y: i32, z: i32) -> f32 {
        match arg {
            Arg::Node(n) => self.val(ctx, n, x, y, z),
            Arg::Const(c) => c,
        }
    }
}

fn round_apply(kind: u8, input: f32, multiple: f32) -> f32 {
    if multiple == 0.0 {
        input
    } else {
        round_to_integer(input / multiple, kind) * multiple
    }
}

fn select_index(thresholds: &[f32], count: usize, input: f32) -> usize {
    for (i, t) in thresholds.iter().enumerate() {
        if input < *t {
            return i;
        }
    }
    count - 1
}

fn binary_search(to: usize, condition: impl Fn(usize) -> bool) -> usize {
    let mut from = 0usize;
    let mut len = to;
    while len > 0 {
        let half = len / 2;
        let middle = from + half;
        if condition(middle) {
            len = half;
        } else {
            from = middle + 1;
            len -= half + 1;
        }
    }
    from
}
