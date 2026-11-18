use crate::density::{Arg, Bin, Net, Node, Spline, Un};
use crate::noise::{Layer, Perlin, Simplex, Stack};

struct Reader<'a> {
    data: &'a [u8],
    pos: usize,
}

impl<'a> Reader<'a> {
    fn take(&mut self, n: usize) -> Option<&'a [u8]> {
        let end = self.pos.checked_add(n)?;
        let slice = self.data.get(self.pos..end)?;
        self.pos = end;
        Some(slice)
    }

    fn u8(&mut self) -> Option<u8> {
        Some(self.take(1)?[0])
    }

    fn i32(&mut self) -> Option<i32> {
        Some(i32::from_be_bytes(self.take(4)?.try_into().ok()?))
    }

    fn usize(&mut self) -> Option<usize> {
        usize::try_from(self.i32()?).ok()
    }

    fn f32(&mut self) -> Option<f32> {
        Some(f32::from_be_bytes(self.take(4)?.try_into().ok()?))
    }

    fn f64(&mut self) -> Option<f64> {
        Some(f64::from_be_bytes(self.take(8)?.try_into().ok()?))
    }

    fn perms(&mut self) -> Option<[u8; 256]> {
        self.take(256)?.try_into().ok()
    }

    fn arg(&mut self) -> Option<Arg> {
        match self.u8()? {
            0 => Some(Arg::Node(self.usize()?)),
            _ => Some(Arg::Const(self.f32()?)),
        }
    }
}

fn bin_kind(code: u8) -> Option<Bin> {
    Some(match code {
        0 => Bin::Add,
        1 => Bin::Sub,
        2 => Bin::Mul,
        3 => Bin::Div,
        4 => Bin::Min,
        5 => Bin::Max,
        _ => return None,
    })
}

fn un_kind(code: u8) -> Option<Un> {
    Some(match code {
        0 => Un::Abs,
        1 => Un::Square,
        2 => Un::Cube,
        3 => Un::Sqrt,
        4 => Un::Leaky,
        5 => Un::Log,
        6 => Un::Negate,
        7 => Un::Reciprocal,
        8 => Un::Sign,
        9 => Un::Squeeze,
        _ => return None,
    })
}

// Parses the program bytes written by the Java translator into a network.
pub fn parse(data: &[u8]) -> Option<Net> {
    let mut r = Reader { data, pos: 0 };
    if r.take(4)? != b"DEN1" {
        return None;
    }
    let stack_count = r.usize()?;
    let mut stacks = Vec::with_capacity(stack_count);
    for _ in 0..stack_count {
        let layer_count = r.usize()?;
        let mut layers = Vec::with_capacity(layer_count);
        for _ in 0..layer_count {
            let smeared = r.u8()? != 0;
            let frequency = r.f64()?;
            let amplitude = r.f32()?;
            let fudge = r.f64()?;
            let offset = [r.f64()?, r.f64()?, r.f64()?];
            let perms = r.perms()?;
            layers.push(Layer {
                noise: Perlin {
                    perms,
                    offset,
                    smeared,
                    fudge_y_scale: fudge,
                },
                frequency,
                amplitude,
            });
        }
        stacks.push(Stack { layers });
    }
    let simplex_count = r.usize()?;
    let mut simplexes = Vec::with_capacity(simplex_count);
    for _ in 0..simplex_count {
        let offset = [r.f64()?, r.f64()?, r.f64()?];
        simplexes.push(Simplex {
            perms: r.perms()?,
            offset,
        });
    }
    let spline_count = r.usize()?;
    let mut splines = Vec::with_capacity(spline_count);
    for _ in 0..spline_count {
        if r.u8()? == 0 {
            splines.push(Spline::Const(r.f32()?));
        } else {
            let coord = r.usize()?;
            let n = r.usize()?;
            let mut locations = Vec::with_capacity(n);
            let mut derivatives = Vec::with_capacity(n);
            let mut values = Vec::with_capacity(n);
            for _ in 0..n {
                locations.push(r.f32()?);
            }
            for _ in 0..n {
                derivatives.push(r.f32()?);
            }
            for _ in 0..n {
                values.push(r.usize()?);
            }
            splines.push(Spline::Multi {
                coord,
                locations,
                derivatives,
                values,
            });
        }
    }
    let node_count = r.usize()?;
    let mut nodes = Vec::with_capacity(node_count);
    for _ in 0..node_count {
        let op = r.u8()?;
        let node = match op {
            0 => Node::Const(r.f32()?),
            1 => Node::Gradient {
                axis: r.u8()?,
                tiling: r.u8()?,
                from: r.i32()?,
                lo: r.i32()?,
                hi: r.i32()?,
                from_value: r.f32()?,
                factor: r.f32()?,
            },
            2 => Node::Dist {
                x: r.i32()?,
                y: r.i32()?,
                z: r.i32()?,
                metric: r.u8()?,
            },
            3 => Node::End { simplex: r.usize()? },
            4 => Node::Noise {
                stack: r.usize()?,
                xz: r.f64()?,
                y: r.f64()?,
            },
            5 => Node::ShiftXz {
                sx: r.usize()?,
                sz: r.usize()?,
                stack: r.usize()?,
                xz: r.f64()?,
                y: r.f64()?,
            },
            6 => Node::ShiftXyz {
                sx: r.usize()?,
                sy: r.usize()?,
                sz: r.usize()?,
                stack: r.usize()?,
                xz: r.f64()?,
                y: r.f64()?,
            },
            7 => Node::ShiftB { stack: r.usize()? },
            8 => Node::Bin {
                kind: bin_kind(r.u8()?)?,
                l: r.usize()?,
                r: r.usize()?,
                bound: r.f32()?,
            },
            9 => Node::ConstBin {
                kind: bin_kind(r.u8()?)?,
                input: r.usize()?,
                c: r.f32()?,
            },
            10 => Node::Unary {
                kind: un_kind(r.u8()?)?,
                input: r.usize()?,
                f: r.f32()?,
            },
            11 => {
                let kind = r.u8()?;
                let input = r.usize()?;
                let multiple = if r.u8()? == 0 { None } else { Some(r.usize()?) };
                Node::Round { kind, input, multiple }
            }
            12 => Node::PowConstBase {
                base: r.f64()?,
                exponent: r.usize()?,
            },
            13 => Node::PowConstExp {
                base: r.usize()?,
                exponent: r.f64()?,
            },
            14 => Node::Pow {
                base: r.usize()?,
                exponent: r.usize()?,
            },
            15 => Node::Lerp {
                alpha: r.usize()?,
                first: r.arg()?,
                second: r.arg()?,
            },
            16 => Node::Clamp {
                input: r.usize()?,
                min: r.f32()?,
                max: r.f32()?,
            },
            17 => Node::RangeChoice {
                input: r.usize()?,
                min: r.f32()?,
                max: r.f32()?,
                in_range: r.arg()?,
                out_range: r.arg()?,
            },
            18 => {
                let input = r.usize()?;
                let n = r.usize()?;
                let mut thresholds = Vec::with_capacity(n);
                for _ in 0..n {
                    thresholds.push(r.f32()?);
                }
                let c = r.usize()?;
                let mut children = Vec::with_capacity(c);
                for _ in 0..c {
                    children.push(r.usize()?);
                }
                Node::Select {
                    input,
                    thresholds,
                    children,
                }
            }
            19 => {
                let root = r.usize()?;
                let n = r.usize()?;
                let mut coords = Vec::with_capacity(n);
                for _ in 0..n {
                    coords.push(r.usize()?);
                }
                Node::Spline { root, coords }
            }
            20 => Node::Top {
                density: r.usize()?,
                upper: r.usize()?,
                lower: r.i32()?,
                cell: r.i32()?,
            },
            21 => Node::Interp {
                input: r.usize()?,
                cxz: r.i32()?,
                cy: r.i32()?,
            },
            22 => Node::SliceX {
                input: r.usize()?,
                x: r.i32()?,
            },
            23 => Node::SliceY {
                input: r.usize()?,
                y: r.i32()?,
            },
            24 => Node::SliceZ {
                input: r.usize()?,
                z: r.i32()?,
            },
            25 => Node::SliceXz {
                input: r.usize()?,
                x: r.i32()?,
                z: r.i32()?,
            },
            26 => Node::Cache {
                input: r.usize()?,
                id: r.usize()?,
            },
            _ => return None,
        };
        nodes.push(node);
    }
    let root = r.usize()?;
    if root >= nodes.len() {
        return None;
    }
    Some(Net {
        nodes,
        stacks,
        simplexes,
        splines,
        root,
    })
}
