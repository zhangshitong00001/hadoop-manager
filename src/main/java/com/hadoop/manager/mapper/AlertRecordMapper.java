package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.AlertRecord;
import org.apache.ibatis.annotations.Param;

public interface AlertRecordMapper extends BaseMapper<AlertRecord> {
    void acknowledge(@Param("id") Long id, @Param("userId") Long userId);
}
