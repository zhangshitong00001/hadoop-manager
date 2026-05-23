package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.ClusterRestartTask;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ClusterRestartTaskMapper extends BaseMapper<ClusterRestartTask> {
    void updateRunningToFailed();
    List<ClusterRestartTask> selectRecent(@Param("limit") int limit);
}
