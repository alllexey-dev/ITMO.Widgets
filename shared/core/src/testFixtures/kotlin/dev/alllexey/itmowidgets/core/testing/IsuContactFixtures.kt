package dev.alllexey.itmowidgets.core.testing

/**
 * ISU's pages 26 and 7 of application 2437 in the shape they had on 2026-12-09, written by hand: every name, contact,
 * id, session number, checksum and identifier is invented, of the same form as the real ones. Only what the parsers
 * read is kept, with some of the page around it so that a selector that reaches too far fails here.
 */
object IsuContactFixtures {
    const val SESSION = "7001234567890"
    const val USER = "100001"
    const val DELETE_IDENTIFIER = "0A1B2C3D4E5F60718293A4B5C6D7E8F90A1B2C3D4E5F60718293A4B5C6D7E8F9"
    const val PAGE_7_URL = "https://isu.ifmo.ru/pls/apex/f?p=2437:7:$SESSION"

    const val ADD_PARAMS = "'P26_CONT_TYPE', 'P26_CONT_WEB', 'P26_CONT_EMAIL', 'P26_CONT_PHONE', 'P26_CONT_PERSONA'"

    /** Two e-mails, a phone, a site and the untitled group with the Telegram name page 7 holds. */
    val ROWS = listOf(
        group("2. E-mail"),
        row(9100001, "anna.example@example.com"),
        row(9100002, "a.example@example.org"),
        group("3. Сайт"),
        row(9100003, "example.com/anna"),
        group("4. Телефон"),
        row(9100004, "+7(921)000-00-00"),
        group("&nbsp;"),
        row(9100005, "anna_example"),
    ).joinToString("\n")

    fun group(title: String) = """<tr><td colspan="3" id="TYPE_CONT" class="apex_report_break">$title</td></tr>
<thead><tr>            <th  id="CONTACT_000" class="report_header" >Контакт</th>            <th  id="DEL_INF_000" class="report_header" style="width:50px">&nbsp;</th></tr>    </thead>
<tbody>"""

    fun row(id: Int, value: String) =
        """<tr><td  class="report_column" headers="CONTACT_000" data-row-id="1" data-order-id="2" >$value</td><td  align="center"  class="report_column" headers="DEL_INF_000" data-row-id="1" data-order-id="3" style="width:50px"><i class="del_kont fa fa-times fa-2x text-danger-click-coh" cont_id="$id"></i></td></tr>"""

    /**
     * Page 26 with [rows] in its table (null: the region without a table, as a report with no rows), the add call's
     * [addParams], and the delete action's [deleteSubmits].
     */
    fun contactsPage(
        rows: String? = ROWS,
        addParams: String = ADD_PARAMS,
        deleteSubmits: String = "#P26_CONT_ID",
        phoneValue: String = "7",
        typeOptions: String = """<option value="email">E-mail</option>
<option value="web">Сайт</option>
<option value="phone">Телефон</option>""",
    ): String = """<!DOCTYPE html>
<html lang="ru"><head><title>Настройка</title>
<script type="text/javascript">
function saveCont() {
  var reqCheck = true, cont_type = ${'$'}v('P26_CONT_TYPE');
  G2.superManLoader();
  runAsyncAjaxRequest3({
    process: 'ADD_CONT',
    param: [$addParams],
    callback: function(e) {
      G2.superManDeloader();
      if (e.response !== "OK" ) {
        G2.notify({ text: e.response, title: "Ошибка", urgent: true, center: true });
      } else {
        ${'$'}('#add_cont').modal('hide');
      }
    }
  });
}
</script></head>
<body>
<form action="wwv_flow.accept" method="post" name="wwv_flow" id="wwvFlowForm" novalidate  enctype="multipart/form-data">
<input type="hidden" name="p_flow_id" value="2437" id="pFlowId" /><input type="hidden" name="p_flow_step_id" value="26" id="pFlowStepId" /><input type="hidden" name="p_instance" value="$SESSION" id="pInstance" /><input type="hidden" name="p_page_submission_id" value="81234567890123" id="pPageSubmissionId" /><input type="hidden" name="p_request" value="" id="pRequest" />
<input type="hidden" name="p_arg_names" value="51234567890123" /><input type="hidden" name="p_t02" id="USER_ID" value="$USER"><input type="hidden" name="p_arg_checksums" value="51234567890123_6A7B8C9D0E1F" />
<input type="hidden" name="p_arg_names" value="51234567890124" /><input type="hidden" name="p_t03" id="USER_FIO" value="[$USER] Примерова А.Б.">
<input type="hidden" name="p_arg_names" value="51234567890125" /><input type="hidden" name="p_t08" id="P26_CONT_ID" value="">
<div id="cont_in" class="panel no-border th-center table-light no-padding-hr" ><div class="panel-heading no-border clearfix"><span class="panel-title"> Контактная информация</span></div>
<div id="report_51234567890126_catch"><div id="cont_in_pagination_top" class="tb-top-pagination clearfix"><table id="cont_in_pagination_top_data"><tr><td></td></tr></table></div>
${rows?.let { """<div class="table-responsive"> <table class="table table-bordered table-striped" id="report_cont_in" summary=" Контактная информация" >
$it
</tbody>
</table> </div>""" } ?: """<span class="nodatafound">Нет данных</span>"""}
<div class="tb-pagination uReportPagination clearfix"><table id="cont_in_pagination_data"></table></div></div></div>
<div id="add_cont" class="modal fade">
<input type="hidden" name="p_arg_names" value="51234567890127" /><select id="P26_CONT_TYPE" name="p_t24" class="selectlist"  size="1" >$typeOptions
</select>
<input type="hidden" name="p_arg_names" value="51234567890128" /><input type="text" id="P26_CONT_EMAIL" name="p_t25" class="text_field"  value="" size="30" maxlength="4000"  />
<input type="hidden" name="p_arg_names" value="51234567890129" /><input type="text" id="P26_CONT_PHONE" class="pixelmask-ready " name="p_t26" value="$phoneValue"  />
<input type="hidden" name="p_arg_names" value="51234567890130" /><input type="text" id="P26_CONT_WEB" class="pixelmask-ready " name="p_t27" value=""  />
<input type="hidden" name="p_arg_names" value="51234567890131" /><input type="hidden" name="p_t28" id="P26_CONT_PERSONA_HIDDENVALUE" value="" /><input class="superlov-input popup_lov form-control " type="text" readonly="readonly" value="" title="" maxlength="4000" size="30" id="P26_CONT_PERSONA"  />
<button value="Сохранить" onclick="saveCont();" class="btn btn-success" type="button">Сохранить</button>
</div>
<input type="hidden" name="p_md5_checksum" value=""  /><input type="hidden" name="p_page_checksum" value="F1E2D3C4B5A69788" id="pPageChecksum" /></form>
<script type="text/javascript">
apex.da.initDaEventList = function(){
apex.da.gEventList = [
{"triggeringElement":"apex.gPageContext${'$'}","triggeringElementType":"DOM_OBJECT","bindType":"bind","bindEventType":"apexbeforepagesubmit",actionList:[{"eventResult":true,"executeOnPageInit":false,"stopExecutionOnError":true,javascriptFunction:function (){ G2.submit();
},"action":"NATIVE_JAVASCRIPT_CODE"}]},
{"triggeringElement":".del_kont","triggeringElementType":"JQUERY_SELECTOR","bindType":"live","bindEventType":"click",actionList:[{"eventResult":true,"executeOnPageInit":false,"stopExecutionOnError":true,javascriptFunction:function (){ if (!confirm('Вы действительно хотите удалить данный контакт?')){
  return false;
}
${'$'}('#P26_CONT_ID').val(${'$'}(this.triggeringElement).attr('cont_id'));
},"action":"NATIVE_JAVASCRIPT_CODE"},{"eventResult":true,"executeOnPageInit":false,"stopExecutionOnError":true,"waitForResult":true,javascriptFunction:apex.da.executePlSqlCode,"ajaxIdentifier":"$DELETE_IDENTIFIER","attribute01":"$deleteSubmits","attribute04":"N","action":"NATIVE_EXECUTE_PLSQL_CODE"},{"eventResult":true,"executeOnPageInit":false,"stopExecutionOnError":true,"affectedElementsType":"REGION","affectedRegionId":"R51234567890126",javascriptFunction:apex.da.refresh,"action":"NATIVE_REFRESH"}]}];
}
</script>
</body></html>"""

    /**
     * Page 7: the social items ([telegram], the rest empty) inside the whole form with what a replay must keep: hidden
     * items with checksums, a file input, the biography's textarea, a checked and an unchecked checkbox, selects with
     * and without a marked option, a superlov, a disabled input, the consultation items the page clears on load, the
     * `ready` action that sets `P0_CURRENT_URL`, and the save button. [extraItem] adds an item this page never had.
     */
    fun socialPage(
        telegram: String = "anna_example",
        consultTime: String = "",
        extraItem: String = "",
        readyScript: String = CURRENT_URL_SCRIPT,
        biography: String = "Учусь на ИТМО.\nЛюблю «задачи».",
    ): String = """<!DOCTYPE html>
<html lang="ru"><head><title>Личные данные</title></head>
<body>
<form action="wwv_flow.accept" method="post" name="wwv_flow" id="wwvFlowForm" novalidate  enctype="multipart/form-data">
<input type="hidden" name="p_flow_id" value="2437" id="pFlowId" /><input type="hidden" name="p_flow_step_id" value="7" id="pFlowStepId" /><input type="hidden" name="p_instance" value="$SESSION" id="pInstance" /><input type="hidden" name="p_page_submission_id" value="81234567890123" id="pPageSubmissionId" /><input type="hidden" name="p_request" value="" id="pRequest" /><input type="hidden" name="p_arg_names" value="61000000000001" /><input type="hidden" name="p_t01" id="WFAPPNM" value="Личный кабинет"><input type="hidden" name="p_arg_checksums" value="61000000000001_AB12CD34EF56" /><input type="hidden" name="p_arg_names" value="61000000000002" /><input type="hidden" name="p_t02" id="USER_ID" value="$USER"><input type="hidden" name="p_arg_checksums" value="61000000000002_0123456789AB" />
<input type="hidden" name="p_arg_names" value="61000000000003" /><input type="file" id="P0_FAKE_FILE_REQ" name="p_t03" />
<input type="hidden" name="p_arg_names" value="61000000000004" /><input type="hidden" name="p_t04" id="P0_CURRENT_URL" value="">
<button type="button" class="navbar-toggle"></button>
<input type="hidden" name="p_arg_names" value="61000000000005" /><textarea id="P7_E_AB" editor-id="P7_E_AB" name="p_t05"  class="hide summernote-instance may-be-it-is-large">$biography</textarea>
<input type="checkbox" id="P7_LANG_BIO_SWITCHER" checked />
<input type="checkbox" name="f01" value="1" checked /><input type="checkbox" name="f02" value="1" />
<input type="hidden" name="p_arg_names" value="61000000000006" /><input type="text" id="P7_E_TWITTER" name="p_t06" class="text_field" value="" placeholder="http://twitter.com/_______" size="30" maxlength="4000" />
<input type="hidden" name="p_arg_names" value="61000000000007" /><input type="text" id="P7_E_VK" name="p_t07" class="text_field" value="" placeholder="http://vk.com/_______" size="30" maxlength="4000" />
<input type="hidden" name="p_arg_names" value="61000000000008" /><input type="text" id="P7_E_LINKEDIN" name="p_t08" class="text_field" value="" size="30" maxlength="4000" />
<input type="hidden" name="p_arg_names" value="61000000000009" /><input type="text" id="P7_E_FB" name="p_t09" class="text_field" value="" size="30" maxlength="4000" />
<input type="hidden" name="p_arg_names" value="61000000000010" /><input type="text" id="P7_E_SKYPE" name="p_t10" class="text_field" value="" size="30" maxlength="4000" />
<input type="hidden" name="p_arg_names" value="61000000000011" /><input type="text" id="P7_E_GOOGLE" name="p_t11" class="text_field" value="" size="30" maxlength="4000" />
<input type="hidden" name="p_arg_names" value="61000000000012" /><input type="text" id="P7_E_LJ" name="p_t12" class="text_field" value="" size="30" maxlength="4000" />
<input type="hidden" name="p_arg_names" value="61000000000013" /><input type="text" id="P7_TELEGRAM" name="p_t13" class="text_field" value="$telegram" placeholder="nickname" size="30" maxlength="4000" />
<button value="Сохранить" id="B4000000000000000001" onclick="javascript:apex.submit('E_S_SAVE');" class="btn btn-success btn-labeled "  type="button">Сохранить</button>
<input type="hidden" name="p_arg_names" value="61000000000014" /><select id="P7_E_FFLANG" name="p_t14" class="selectlist"  size="1" ><option value="" selected="selected" >-</option>
<option value="1">Английский</option>
</select>
<input type="hidden" name="p_arg_names" value="61000000000015" /><input type="text" id="P7_E_FFLNAME" name="p_t15" class="text_field" value="" disabled />
<input type="hidden" name="p_arg_names" value="61000000000016" /><input type="hidden" name="p_t16" id="P7_E_CONSULT_ID" value="42">
<input type="hidden" name="p_arg_names" value="61000000000017" /><select id="P7_E_CONSULT_TYPE" name="p_t17" class="selectlist"  size="1" ><option value="1">консультация</option>
<option value="2" selected="selected">ликвидация задолженности</option>
</select>
<input type="hidden" name="p_arg_names" value="61000000000018" /><script>
${'$'}(document).ready (function () { PixelMask.mask["P7_E_CONSULT_TIME"] = function (selector) {${'$'}((selector==undefined ? "#P7_E_CONSULT_TIME" : selector)).mask("99:99"); return }; });
</script>
<input type="text" id="P7_E_CONSULT_TIME" class="pixelmask-ready " name="p_t18" value="$consultTime" placeholder="__:__" />
<input type="hidden" name="p_arg_names" value="61000000000019" /><input type="hidden" name="p_t19" id="P7_E_CONSULT_BUILDING_HIDDENVALUE" value="7" /><input type="text" class="superlov-input popup_lov form-control" readonly="readonly" value="Кронверкский" id="P7_E_CONSULT_BUILDING" />
$extraItem
<input type="hidden" name="p_arg_names" value="61000000000020" /><input type="hidden" name="p_t20" id="P7_TASK_ID" value="">
<input type="hidden" name="p_md5_checksum" value=""  /><input type="hidden" name="p_page_checksum" value="F1E2D3C4B5A69788" id="pPageChecksum" /></form>
<script type="text/javascript">
apex.da.initDaEventList = function(){
apex.da.gEventList = [
{"triggeringElementType":"BUTTON","triggeringButtonId":"B4000000000000000002","bindType":"bind","bindEventType":"click",actionList:[{"eventResult":true,"executeOnPageInit":true,"stopExecutionOnError":true,"affectedElementsType":"ITEM","affectedElements":"P7_E_CONSULT_ID,P7_E_CONSULT_TYPE,P7_E_CONSULT_TIME,P7_E_CONSULT_BUILDING",javascriptFunction:apex.da.clear,"action":"NATIVE_CLEAR"},{"eventResult":true,"executeOnPageInit":false,"stopExecutionOnError":true,javascriptFunction:function (){ javascript:addConsult();
},"action":"NATIVE_JAVASCRIPT_CODE"}]},
{"bindEventType":"ready",actionList:[{"eventResult":true,"executeOnPageInit":false,"stopExecutionOnError":true,javascriptFunction:function (){ $readyScript
},"action":"NATIVE_JAVASCRIPT_CODE"}]}];
}
</script>
</body></html>"""

    const val CURRENT_URL_SCRIPT = "\$('#P0_CURRENT_URL').val(window.location.href); \$s('P0_CURRENT_URL', window.location.href);"
}
