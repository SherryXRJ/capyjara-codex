package com.capyjara.authorizationserver.entity.dictionary;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("sys_dict_value")
public class SysDictValueEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;

    @TableField("dict_type_id")
    private Integer dictTypeId;

    @TableField("dict_value")
    private String dictValue;

    @TableField("dict_label")
    private String dictLabel;

    @TableField("sort_order")
    private Integer sortOrder;

    @TableField("built_in_flag")
    private String builtInFlag;

    @TableField("create_by")
    private Integer createBy;

    @TableField("create_at")
    private LocalDateTime createAt;

    @TableField("update_by")
    private Integer updateBy;

    @TableField("update_at")
    private LocalDateTime updateAt;

    @TableField("delete_at")
    private LocalDateTime deleteAt;

    @TableLogic(value = "NO", delval = "null")
    @TableField("delete_flag")
    private String deleteFlag;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Integer getDictTypeId() {
        return dictTypeId;
    }

    public void setDictTypeId(Integer dictTypeId) {
        this.dictTypeId = dictTypeId;
    }

    public String getDictValue() {
        return dictValue;
    }

    public void setDictValue(String dictValue) {
        this.dictValue = dictValue;
    }

    public String getDictLabel() {
        return dictLabel;
    }

    public void setDictLabel(String dictLabel) {
        this.dictLabel = dictLabel;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getBuiltInFlag() {
        return builtInFlag;
    }

    public void setBuiltInFlag(String builtInFlag) {
        this.builtInFlag = builtInFlag;
    }

    public Integer getCreateBy() {
        return createBy;
    }

    public void setCreateBy(Integer createBy) {
        this.createBy = createBy;
    }

    public LocalDateTime getCreateAt() {
        return createAt;
    }

    public void setCreateAt(LocalDateTime createAt) {
        this.createAt = createAt;
    }

    public Integer getUpdateBy() {
        return updateBy;
    }

    public void setUpdateBy(Integer updateBy) {
        this.updateBy = updateBy;
    }

    public LocalDateTime getUpdateAt() {
        return updateAt;
    }

    public void setUpdateAt(LocalDateTime updateAt) {
        this.updateAt = updateAt;
    }

    public LocalDateTime getDeleteAt() {
        return deleteAt;
    }

    public void setDeleteAt(LocalDateTime deleteAt) {
        this.deleteAt = deleteAt;
    }

    public String getDeleteFlag() {
        return deleteFlag;
    }

    public void setDeleteFlag(String deleteFlag) {
        this.deleteFlag = deleteFlag;
    }
}
