import request from '../utils/request'

// 我的笔记（可按课程过滤）
export function getNotes(courseId) {
  return request({
    url: '/learning/notes',
    method: 'get',
    params: { courseId },
  })
}

// 添加笔记
export function addNote(data) {
  return request({
    url: '/learning/note',
    method: 'post',
    data: {
      courseId: data.courseId,
      sectionId: data.sectionId,
      content: data.content,
    },
  })
}

// 删除笔记（只能删自己的）
export function deleteNote(id) {
  return request({
    url: `/learning/note/${id}`,
    method: 'delete',
  })
}
