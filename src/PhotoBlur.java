package com.justawesome360.comingsoon;

/** Applies either a separable Gaussian or a round aperture to a reduced-resolution image. */
final class PhotoBlur {
    private PhotoBlur() {}

    static int[] render(int[] pixels, int width, int height, int radius, boolean bokeh) {
        if (radius == 0) {
            return pixels;
        }
        if (bokeh) {
            return aperture(pixels, width, height, radius);
        }
        int[] kernel = new int[radius + 1];
        double sigma = Math.max(radius / 2.5, 0.6);
        for (int d = 0; d <= radius; d++) {
            kernel[d] = (int) Math.round(1024 * Math.exp(-d * d / (2 * sigma * sigma)));
        }
        int[] columns = gaussianRows(pixels, width, height, kernel);
        return gaussianRows(columns, height, width, kernel);
    }

    // Transpose on output so the second pass can use the same row filter.
    private static int[] gaussianRows(int[] source, int width, int height, int[] kernel) {
        int[] out = new int[source.length];
        int radius = kernel.length - 1;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int red = 0, green = 0, blue = 0, total = 0;
                int end = Math.min(x + radius, width - 1);
                for (int i = Math.max(0, x - radius); i <= end; i++) {
                    int color = source[y * width + i];
                    int weight = kernel[Math.abs(i - x)];
                    red += (color >> 16 & 255) * weight;
                    green += (color >> 8 & 255) * weight;
                    blue += (color & 255) * weight;
                    total += weight;
                }
                out[x * height + y] = 0xff000000 | ((red + total / 2) / total << 16)
                    | ((green + total / 2) / total << 8) | (blue + total / 2) / total;
            }
        }
        return out;
    }

    // Row prefix sums make each horizontal slice of the disk constant time.
    // Average squared intensities for bright, circular out-of-focus highlights.
    private static int[] aperture(int[] pixels, int width, int height, int radius) {
        int stride = width + 1;
        int[] reds = new int[height * stride];
        int[] greens = new int[height * stride];
        int[] blues = new int[height * stride];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int color = pixels[y * width + x];
                int i = y * stride + x;
                int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
                reds[i + 1] = reds[i] + red * red;
                greens[i + 1] = greens[i] + green * green;
                blues[i + 1] = blues[i] + blue * blue;
            }
        }
        int[] spans = new int[radius + 1];
        for (int dy = 0; dy <= radius; dy++) {
            spans[dy] = (int) Math.sqrt(radius * radius - dy * dy);
        }
        int[] out = new int[pixels.length];
        for (int y = 0; y < height; y++) {
            int end = Math.min(y + radius, height - 1);
            for (int x = 0; x < width; x++) {
                int red = 0, green = 0, blue = 0, count = 0;
                for (int row = Math.max(0, y - radius); row <= end; row++) {
                    int span = spans[Math.abs(row - y)];
                    int start = row * stride + Math.max(0, x - span);
                    int stop = row * stride + Math.min(width, x + span + 1);
                    red += reds[stop] - reds[start];
                    green += greens[stop] - greens[start];
                    blue += blues[stop] - blues[start];
                    count += stop - start;
                }
                out[y * width + x] = 0xff000000 | ((int) Math.sqrt(red / count) << 16)
                    | ((int) Math.sqrt(green / count) << 8) | (int) Math.sqrt(blue / count);
            }
        }
        return out;
    }
}
