package com.hadoop.manager.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hadoop.manager.entity.ClusterRestartStep;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ClusterRestartStepMapper extends BaseMapper<ClusterRestartStep> {
    void insertBatch(@Param("list") List<ClusterRestartStep> steps);
    List<ClusterRestartStep> selectByTaskId(@Param("taskId") Long taskId);
    void updateByStepKey(ClusterRestartStep step);
}
