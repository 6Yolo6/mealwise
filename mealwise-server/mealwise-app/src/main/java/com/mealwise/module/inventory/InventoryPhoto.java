package com.mealwise.module.inventory;

import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

final class InventoryPhoto {
    private static final String PREFIX = "data:image/jpeg;base64,";

    private InventoryPhoto() {}

    static String validate(String value) {
        if (value == null || value.isEmpty()) return null;
        if (!value.startsWith(PREFIX)) throw invalid();
        try {
            byte[] bytes = Base64.getDecoder().decode(value.substring(PREFIX.length()));
            try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
                var reader = ImageIO.getImageReadersByFormatName("JPEG").next();
                try {
                    reader.setInput(input);
                    if (reader.getWidth(0) > 224 || reader.getHeight(0) > 224) throw invalid();
                    reader.read(0);
                } finally {
                    reader.dispose();
                }
            }
            return value;
        } catch (IOException | IllegalArgumentException failure) {
            throw invalid();
        }
    }

    private static BizException invalid() {
        return new BizException(ErrorCode.INVALID_PARAM, "食材缩略图无效，请重新选择照片");
    }
}
